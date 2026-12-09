#!/usr/bin/env python3
"""Stdlib-only HTTP test client + Kepler-Web runner. See tools/tests/README.md.

    from webclient import *
    create_db(db); uid = create_web_user(db, 'alice', 'secret123', rank=7)
    with Server(db) as game, WebServer(db, rcon_port=game.rcon_port) as web:
        w = WebClient(web.port)
        r = w.post_form('/account/submit', {'username': 'alice', 'password': 'secret123'})
        assert r.status == 302 and r.location == '/me'
        r = w.get('/me'); assert r.status == 200 and 'alice' in r.text
        print(web.error_log())                    # must be '' (error.web.log)
"""
import http.client, http.cookiejar, os, subprocess, sys, time, urllib.error, urllib.parse, urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from v14client import *  # noqa: E402,F401,F403  (create_db, create_user, sql, rcon, Server, V14Client ...)
from v14client import Process, unzip_dist, free_port  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))


class Response:
    def __init__(self, status, headers, body):
        self.status, self.headers, self.body = status, headers, body
        self.text = body.decode('utf-8', 'replace')
        self.location = headers.get('Location')

    def __repr__(self):
        return '<Response %d %s %d bytes>' % (self.status, self.location or '', len(self.body))


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k):
        return None


class WebClient:
    """Browser-like client: keeps cookies, does not follow redirects unless follow=True."""

    def __init__(self, port, host='127.0.0.1'):
        self.base = 'http://%s:%d' % (host, port)
        self.host, self.port = host, port
        self.jar = http.cookiejar.CookieJar()
        self._open = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar), _NoRedirect).open
        self._follow = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar)).open

    def request(self, method, path, data=None, follow=False, headers=None):
        req = urllib.request.Request(self.base + path, data=data, method=method, headers=headers or {})
        try:
            with (self._follow if follow else self._open)(req, timeout=15) as r:
                return Response(r.status, r.headers, r.read())
        except urllib.error.HTTPError as e:  # 3xx without follow, 4xx, 5xx
            return Response(e.code, e.headers, e.read())

    def get(self, path, follow=False, headers=None):
        return self.request('GET', path, follow=follow, headers=headers)

    def post_form(self, path, fields, follow=False, headers=None):
        data = urllib.parse.urlencode(fields).encode()
        h = {'Content-Type': 'application/x-www-form-urlencoded', **(headers or {})}
        return self.request('POST', path, data, follow, h)

    def raw(self, method, path, headers=None, body=None):
        """Send the path exactly as given (urllib would not, e.g. for '/../x'); no cookies."""
        c = http.client.HTTPConnection(self.host, self.port, timeout=15)
        c.request(method, path, body=body, headers=headers or {})
        r = c.getresponse()
        resp = Response(r.status, r.headers, r.read())
        c.close()
        return resp

    def cookie(self, name):
        return next((c.value for c in self.jar if c.name == name), None)


_hashes = {}
_web_lib = None

def web_lib():
    """lib/ dir of the built Kepler-Web dist (unzipped once per process), for java -cp '<lib>/*'."""
    global _web_lib
    if _web_lib is None:
        _web_lib = os.path.join(unzip_dist('Kepler-Web'), 'lib')
    return _web_lib

def java_bin():
    return os.path.join(JAVA_HOME, 'bin', 'java') if JAVA_HOME else 'java'

def hash_password(password):
    """Argon2 hash from the server's encoder (Argon2Hash.java with the lib/ of the built Kepler-Web dist)."""
    if password not in _hashes:
        out = subprocess.run([java_bin(), '-cp', web_lib() + '/*', os.path.join(HERE, 'Argon2Hash.java'), password],
                             capture_output=True, text=True, check=True).stdout.split()
        _hashes[password] = out[-1]
    return _hashes[password]

def create_web_user(db, username, password, ticket=None, **cols):
    """create_user() with a real password hash (web login / TRY_LOGIN work). Returns the user id."""
    uid = create_user(db, username, ticket or ('t-' + username), **cols)
    sql(db, "UPDATE users SET password='%s' WHERE id=%d" % (hash_password(password), uid))
    return uid


class WebServer(Process):
    """Kepler-Web dist against `db` on a free port. Config comes from env (webserver-config.ini keys, '.' -> '_',
    upper case). Templates: the repo's tools/www-tpl unless use_repo_templates=False (then the zip's copy).
    Attributes: port, dir. Methods: stop(), log(), error_log()."""
    ready, error_file = 'Web server is listening', 'error.web.log'

    def __init__(self, db, rcon_port=None, extra_env=None, use_repo_templates=True, boot_timeout=60, port=None):
        self.port = port or free_port()  # pass a port to put it into SITE_PATH (absolute form actions)
        env = dict(MYSQL_HOSTNAME=MYSQL_HOST or '127.0.0.1', MYSQL_DATABASE=db, BIND_IP='127.0.0.1',
                   BIND_PORT=str(self.port), RCON_PORT=str(rcon_port or 1))
        if use_repo_templates:
            env['TEMPLATE_DIRECTORY'] = os.path.join(REPO, 'tools/www-tpl')
        env.update(extra_env or {})
        self.start('Kepler-Web', env, boot_timeout)
