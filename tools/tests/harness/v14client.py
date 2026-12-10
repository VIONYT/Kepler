#!/usr/bin/env python3
"""Kepler v14 test client + server/DB harness (stdlib only). See tools/tests/README.md.

Wire format (verified against Kepler source):
  client->server: B64(len,3) + B64(header,2) + body     (NetworkDecoder; len counts header+body)
  server->client: B64(header,2) + body + chr(1)         (NetworkEncoder/NettyResponse)
  request body readers (NettyRequest): readInt/readBoolean = VL64, readString = B64(len,2)+bytes,
  contents() = raw remaining bytes (used e.g. by TRYFLAT/GOTOFLAT/ROOM_DIRECTORY).
  response body writers (NettyResponse): writeInt = VL64, writeString = bytes+chr(2), writeKeyValue = k:v chr(13).
Charset is ISO-8859-1.

Environment:
  KEPLER_TEST_MYSQL_USER / _PASSWORD / _HOST   admin access for the mariadb/mysql CLI (default root, no password, socket)
  KEPLER_TEST_KEEP=1                           keep the temp run dirs (server/web logs) after the scenario
  KEPLER_TEST_JAVA_HOME                        JDK 25 for gradle/servers (default /usr/lib/jvm/java-25-openjdk-amd64 if it
                                               exists, else JAVA_HOME)
"""
import atexit, os, re, shutil, signal, socket, struct, subprocess, sys, time, glob, tempfile, zipfile

REPO = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..'))
DB_PREFIX = 'kepler_t_'
_JDK25 = '/usr/lib/jvm/java-25-openjdk-amd64'
JAVA_HOME = os.environ.get('KEPLER_TEST_JAVA_HOME') or (_JDK25 if os.path.isdir(_JDK25) else os.environ.get('JAVA_HOME', ''))
MYSQL_HOST = os.environ.get('KEPLER_TEST_MYSQL_HOST', '')

# SIGTERM (run_all timeout, kill) -> normal exit, so finally blocks and atexit (drop DB, stop servers) run
signal.signal(signal.SIGTERM, lambda *a: sys.exit(143))

# ---------------------------------------------------------------- encoding

def b64(i, n=2):
    return bytes(0x40 + ((i >> ((n - j) * 6)) & 0x3f) for j in range(1, n + 1))

def b64_decode(bs):
    v = 0
    for c in bs:
        v = v * 64 + (c - 0x40)
    return v

def vl64(i):
    neg = 4 if i < 0 else 0
    i = abs(i)
    out = [64 + (i & 3)]
    i >>= 2
    while i:
        out.append(64 + (i & 0x3f))
        i >>= 6
    out[0] |= len(out) << 3 | neg
    return bytes(out)

def vl64_decode(bs, pos=0):
    """Returns (value, new_pos)."""
    n = bs[pos] >> 3 & 7
    v = bs[pos] & 3
    shift = 2
    for k in range(1, n):
        v |= (bs[pos + k] & 0x3f) << shift
        shift += 6
    return (-v if bs[pos] & 4 else v), pos + n

def enc(s):
    return s.encode('latin-1') if isinstance(s, str) else bytes(s)

def string(s):
    """String as NettyRequest.readString() expects: B64(len,2) + bytes."""
    s = enc(s)
    return b64(len(s), 2) + s

def boolean(b):
    return vl64(1 if b else 0)

def body(*parts):
    """body(1, 'abc', True, b'raw') -> ints/bools as VL64, str via string(), bytes raw."""
    out = b''
    for p in parts:
        if isinstance(p, bool): out += boolean(p)
        elif isinstance(p, int): out += vl64(p)
        elif isinstance(p, str): out += string(p)
        else: out += bytes(p)
    return out


class Reader:
    """Parse a server->client body (writeInt/writeString/writeKeyValue output)."""
    def __init__(self, data):
        self.d, self.p = data, 0

    def int(self):
        v, self.p = vl64_decode(self.d, self.p)
        return v

    def bool(self):
        return self.int() == 1

    def string(self, term=2):
        e = self.d.index(term, self.p)
        s = self.d[self.p:e].decode('latin-1')
        self.p = e + 1
        return s

    def rest(self):
        return self.d[self.p:].decode('latin-1')


def readable(data):
    """Body with control chars shown as {n} like Kepler's packet log."""
    return ''.join('{%d}' % c if c < 14 else chr(c) for c in data)

# ---------------------------------------------------------------- header names (parsed from source)

_NAMES = None

def header_names(repo=REPO):
    """{'in': {id: name}, 'out': {id: name}} read from MessageHandler.java and outgoing composers."""
    global _NAMES
    if _NAMES is None:
        src = os.path.join(repo, 'Kepler-Server/src/main/java/org/alexdev/kepler/messages')
        n_in, n_out = {}, {}
        try:
            for m in re.finditer(r'registerEvent\((\d+),\s*new (\w+)\(', open(os.path.join(src, 'MessageHandler.java')).read()):
                n_in.setdefault(int(m[1]), m[2])
            for f in glob.glob(os.path.join(src, 'outgoing/**/*.java'), recursive=True):
                m = re.search(r'short getHeader\(\)\s*\{\s*return (\d+);', open(f).read())
                if m:
                    n_out.setdefault(int(m[1]), os.path.basename(f)[:-5])
        except OSError:
            pass
        n_out.update({24: 'CHAT_MESSAGE(CHAT)', 25: 'CHAT_MESSAGE(WHISPER)', 26: 'CHAT_MESSAGE(SHOUT)'})  # enum header
        _NAMES = {'in': n_in, 'out': n_out}
    return _NAMES

def out_name(h):
    return header_names()['out'].get(h, '?')

# ---------------------------------------------------------------- client

class V14Client:
    PING, PONG = 50, 196

    def __init__(self, verbose=False):
        self.sock, self.buf, self.verbose, self.log = None, b'', verbose, []  # log: every packet received

    def connect(self, host='127.0.0.1', port=12321, timeout=10):
        self.sock = socket.create_connection((host, port), timeout=timeout)
        return self

    def close(self):
        if self.sock:
            self.sock.close()
            self.sock = None

    def send(self, header_id, body_bytes=b''):
        data = b64(header_id, 2) + enc(body_bytes)
        if self.verbose:
            print('>> %d %s %s' % (header_id, header_names()['in'].get(header_id, '?'), readable(data[2:])))
        self.sock.sendall(b64(len(data), 3) + data)

    def _pop(self):
        i = self.buf.find(b'\x01')
        if i < 0:
            return None
        pkt, self.buf = self.buf[:i], self.buf[i + 1:]
        h, b = b64_decode(pkt[:2]), pkt[2:]
        if h == self.PING:
            self.send(self.PONG)
        if self.verbose:
            print('<< %d %s %s' % (h, out_name(h), readable(b)))
        self.log.append((h, b))
        return h, b

    def recv_all(self, timeout=1.5, max_time=10):
        """Collect packets until no data arrived for `timeout` seconds (or max_time passed: rooms with
        bots stream USER_STATUSES forever). Returns [(header_id, raw_body)].
        PING is auto-answered with PONG. shortcut: splits on chr(1), breaks if a body ever contains chr(1)."""
        out, end = [], time.time() + max_time
        self.sock.settimeout(timeout)
        while time.time() < end:
            p = self._pop()
            if p:
                out.append(p)
                continue
            try:
                chunk = self.sock.recv(65536)
            except socket.timeout:
                return out
            if not chunk:
                return out  # server closed connection
            self.buf += chunk
        return out

    def wait_for(self, header_id, timeout=5):
        """Read until a packet with header_id arrives; returns its body (or None on timeout).
        Packets read on the way are kept in self.log."""
        end = time.time() + timeout
        while time.time() < end:
            p = self._pop()
            if p:
                if p[0] == header_id:
                    return p[1]
                continue
            self.sock.settimeout(max(0.05, end - time.time()))
            try:
                chunk = self.sock.recv(65536)
            except socket.timeout:
                break
            if not chunk:
                break
            self.buf += chunk
        return None

    def login_sso(self, ticket):
        """INIT_CRYPTO(206) -> GENERATEKEY(202) -> SSO(204). Returns packets received; raises if no LOGIN(3)."""
        pk = self.recv_all(1.0)  # HELLO (0)
        self.send(206)
        pk += self.recv_all(1.0)  # CRYPTO_PARAMETERS (277)
        self.send(202)
        pk += self.recv_all(1.0)  # SESSION_PARAMETERS (257), AVAILABLE_SETS (8)
        self.send(204, string(ticket))
        pk += self.recv_all(1.5)  # LOGIN (3), RIGHTS (2), ...
        if not any(h == 3 for h, _ in pk):
            raise RuntimeError('SSO login failed, got: %s' % [(h, out_name(h)) for h, _ in pk])
        return pk

    def login_password(self, username, password):
        """Same handshake but TRY_LOGIN(4) with plain password (needs a bcrypt/argon hash in DB - prefer SSO)."""
        self.recv_all(1.0); self.send(206); self.recv_all(1.0); self.send(202); self.recv_all(1.0)
        self.send(4, string(username) + string(password))
        return self.recv_all(1.5)

    # --- room helpers
    def enter_public_room(self, room_id):
        """ROOM_DIRECTORY(2) 'A'+VL64(id), then the load packets the client sends after ROOM_READY."""
        self.send(2, b'A' + vl64(room_id))
        pk = self.recv_all(1.5)
        for h in (60, 61, 62, 63, 64):  # G_HMAP, G_USRS, G_OBJS, G_ITEMS, G_STAT
            self.send(h)
        return pk + self.recv_all(1.5)

    def enter_flat(self, room_id, password=None):
        """ROOM_DIRECTORY 'B' -> TRYFLAT(57) 'id[/pw]' -> GOTOFLAT(59) 'id' -> G_* load packets."""
        self.send(2, b'B' + vl64(room_id))
        pk = self.recv_all(1.0)
        self.send(57, str(room_id) + ('/' + password if password is not None else ''))
        pk += self.recv_all(1.0)
        self.send(59, str(room_id))
        pk += self.recv_all(1.5)
        for h in (60, 61, 62, 63, 64):
            self.send(h)
        return pk + self.recv_all(1.5)

    def chat(self, text):
        self.send(52, string(text))
        return self.recv_all(1.0)


def summary(packets):
    return ', '.join('%d %s' % (h, out_name(h)) for h, _ in packets)

def find(packets, header_id):
    """First body with header_id, or None."""
    return next((b for h, b in packets if h == header_id), None)

# ---------------------------------------------------------------- RCON

def rcon(port, header, host='127.0.0.1', **params):
    """Send one RCON message (RconNetworkDecoder format: int32 len, str header, int32 n, n*(str k, str v);
    str = int32 len + bytes). Headers: refresh_looks, hotel_alert, refresh_club, refresh_hand, refresh_credits..."""
    s = lambda x: struct.pack('>i', len(enc(str(x)))) + enc(str(x))
    payload = s(header) + struct.pack('>i', len(params)) + b''.join(s(k) + s(v) for k, v in params.items())
    with socket.create_connection((host, port), timeout=5) as c:
        c.sendall(struct.pack('>i', len(payload)) + payload)
        time.sleep(0.3)


# ---------------------------------------------------------------- checks

FAILS = []

def check(name, cond, info=''):
    """Print one check line; failed checks are collected in FAILS. Returns cond."""
    print('%-72s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else str(info)[:900]), flush=True)
    if not cond:
        FAILS.append(name)
    return cond

def done():
    """Print the summary and exit (1 if any check failed)."""
    print('\n%d failure(s)%s' % (len(FAILS), ': ' + '; '.join(FAILS) if FAILS else ' - ALL OK'))
    sys.exit(1 if FAILS else 0)

# ---------------------------------------------------------------- DB (admin access via the mariadb/mysql CLI)

def _mysql_cmd():
    cli = shutil.which('mariadb') or shutil.which('mysql')
    if not cli:
        raise RuntimeError('mariadb/mysql CLI not found')
    cmd = [cli, '-u' + os.environ.get('KEPLER_TEST_MYSQL_USER', 'root')]
    if MYSQL_HOST:
        cmd.append('-h' + MYSQL_HOST)
    return cmd

def _mysql_env():
    pw = os.environ.get('KEPLER_TEST_MYSQL_PASSWORD')
    return dict(os.environ, MYSQL_PWD=pw) if pw else None  # MYSQL_PWD keeps the password out of argv

def _check_db_name(db):
    if db == 'kepler' or not re.fullmatch(DB_PREFIX + r'\w+', db):
        raise ValueError('refusing to touch DB %r: test DBs must be named %s*' % (db, DB_PREFIX))

def sql(db, query):
    """Run SQL as admin via the CLI; returns stdout (tab separated, no header). db must be a test DB or 'mysql'."""
    if db != 'mysql':
        _check_db_name(db)
    r = subprocess.run(_mysql_cmd() + ['-N', '-B', db, '-e', query], capture_output=True, text=True, env=_mysql_env())
    if r.returncode:
        raise RuntimeError('SQL failed: %s\n%s' % (query, r.stderr))
    return r.stdout

def import_sql(db, data):
    """Pipe an SQL script (bytes) into db."""
    _check_db_name(db)
    subprocess.run(_mysql_cmd() + [db], input=data, check=True, env=_mysql_env())

def drop_db(db):
    _check_db_name(db)
    # DROP keeps the grant from create_db; REVOKE errors when already revoked (drop_db runs twice in web scenarios)
    subprocess.run(_mysql_cmd() + ['-e', "DROP DATABASE IF EXISTS `%s`; REVOKE ALL PRIVILEGES ON `%s`.* FROM 'kepler'@'localhost'"
                                   % (db, db)], env=_mysql_env(), stderr=subprocess.DEVNULL)

_created = set()

def create_db(db, schema=None):
    """Drop+create `db` (must start with kepler_t_), import tools/kepler.sql (or the `schema` file), grant it to the
    app user kepler@localhost (created with password verysecret if missing). The DB is dropped when the process exits."""
    _check_db_name(db)
    sql('mysql', "DROP DATABASE IF EXISTS `%s`; CREATE DATABASE `%s`; "
                 "CREATE USER IF NOT EXISTS 'kepler'@'localhost' IDENTIFIED BY 'verysecret'; "
                 "GRANT ALL ON `%s`.* TO 'kepler'@'localhost';" % (db, db, db))
    if db not in _created:
        _created.add(db)
        atexit.register(drop_db, db)
    with open(schema or os.path.join(REPO, 'tools/kepler.sql'), 'rb') as f:
        import_sql(db, f.read())

def create_user(db, username, ticket, rank=1, credits=500, figure='1000118001270012900121001',
                sex='M', **cols):
    """Insert (or update) a user with the given sso_ticket. Returns the user id. Extra columns via **cols.
    Re-run before every login: reset.sso.after.login=true clears the ticket after use."""
    q = lambda v: "'%s'" % str(v).replace("\\", "\\\\").replace("'", "''")
    c = dict(username=username, password='x', figure=figure, sex=sex, credits=credits, rank=rank,
             birthday='01.01.1990', email=username + '@example.com', sso_ticket=ticket, **cols)
    uid = sql(db, "SELECT id FROM users WHERE username=%s LIMIT 1" % q(username)).split()
    if uid:
        sql(db, "UPDATE users SET sso_ticket=%s WHERE id=%s" % (q(ticket), uid[0]))
        return int(uid[0])
    uid = sql(db, "INSERT INTO users (%s) VALUES (%s); SELECT LAST_INSERT_ID();" %
              (','.join('`%s`' % k for k in c), ','.join(map(q, c.values())))).split()
    return int(uid[0])

def create_flat(db, owner_id, name='Test flat', model='model_a', **cols):
    """Insert a guest room owned by owner_id. Returns room id."""
    q = lambda v: "'%s'" % str(v).replace("\\", "\\\\").replace("'", "''")
    c = dict(owner_id=owner_id, category=2, name=name, description='', model=model, **cols)
    return int(sql(db, "INSERT INTO rooms (%s) VALUES (%s); SELECT LAST_INSERT_ID();" %
                   (','.join(c), ','.join(map(q, c.values())))).split()[0])

# ---------------------------------------------------------------- build + server

def java_env(**extra):
    env = dict(os.environ, **extra)
    if JAVA_HOME:
        env['JAVA_HOME'] = JAVA_HOME
    return env

def build_dist():
    """./gradlew distZip: Kepler-Server.zip and Kepler-Web.zip."""
    subprocess.run(['./gradlew', '--no-daemon', '-q', 'distZip'], cwd=REPO, env=java_env(), check=True)

_run_root = None

def run_root():
    """Per-process temp dir for server/web run dirs (removed at exit unless KEPLER_TEST_KEEP=1)."""
    global _run_root
    if _run_root is None:
        _run_root = tempfile.mkdtemp(prefix='kepler-test.')
        if os.environ.get('KEPLER_TEST_KEEP'):
            print('run dirs kept in', _run_root)
        else:
            atexit.register(shutil.rmtree, _run_root, True)
    return _run_root

def unzip_dist(module):
    """Unzip <module>/build/distributions/<module>.zip into a fresh temp dir; returns the module dir."""
    zp = os.path.join(REPO, module, 'build/distributions', module + '.zip')
    if not os.path.exists(zp):
        raise RuntimeError('%s missing: run ./gradlew distZip or tools/tests/run_all.py' % zp)
    root = tempfile.mkdtemp(prefix=module + '.', dir=run_root())
    zipfile.ZipFile(zp).extractall(root)
    d = os.path.join(root, module)
    os.chmod(os.path.join(d, 'bin', module), 0o755)
    return d

def free_port():
    with socket.socket() as s:
        s.bind(('127.0.0.1', 0))
        return s.getsockname()[1]


class Process:
    """A dist started in background; log(), error_log(), stop(), context manager."""
    ready, error_file = None, None

    def start(self, module, env, boot_timeout):
        self.dir = unzip_dist(module)
        self.out = open(os.path.join(self.dir, 'out.log'), 'w')
        self.proc = subprocess.Popen(['bin/' + module], cwd=self.dir, env=java_env(**env), stdout=self.out,
                                     stderr=subprocess.STDOUT, start_new_session=True)
        atexit.register(self.stop)  # own session: signals to the scenario never reach it, even mid-boot
        end = time.time() + boot_timeout
        while self.ready not in self.log():
            if self.proc.poll() is not None or time.time() > end:
                self.stop()
                raise RuntimeError('%s did not start:\n%s%s' % (module, self.log()[-3000:], self.error_log()))
            time.sleep(0.3)

    def _read(self, name):
        try:
            return open(os.path.join(self.dir, name), errors='replace').read()
        except OSError:
            return ''

    def log(self):
        return self._read('out.log')

    def error_log(self):
        return self._read(self.error_file)

    def stop(self):
        if self.proc.poll() is None:
            os.killpg(self.proc.pid, signal.SIGTERM)
            try:
                self.proc.wait(15)
            except subprocess.TimeoutExpired:
                os.killpg(self.proc.pid, signal.SIGKILL)
        self.out.close()

    def __enter__(self):
        return self

    def __exit__(self, *a):
        self.stop()


class Server(Process):
    """Kepler-Server dist against `db` on free ports. Attributes: port (game), mus_port, rcon_port, dir.
    extra_env: server.ini overrides (key a.b -> A_B)."""
    ready, error_file = 'Game server is listening', 'error.log'

    def __init__(self, db, boot_timeout=60, extra_env=None):
        self.port, self.mus_port, self.rcon_port = free_port(), free_port(), free_port()
        self.start('Kepler-Server', dict(MYSQL_HOSTNAME=MYSQL_HOST or '127.0.0.1', MYSQL_DATABASE=db,
                                         SERVER_PORT=str(self.port), MUS_PORT=str(self.mus_port),
                                         RCON_PORT=str(self.rcon_port), **(extra_env or {})), boot_timeout)
        time.sleep(1)
