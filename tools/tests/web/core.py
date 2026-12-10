#!/usr/bin/env python3
"""Kepler-Web core e2e: login/me/client/SSO into the game server/logout + security checks."""
import os, re, subprocess, sys, threading, time
from concurrent.futures import ThreadPoolExecutor
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_core'
fails = []

def check(name, cond, info=''):
    print('%-58s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else info))
    if not cond:
        fails.append(name)

create_db(DB)
uid = create_web_user(DB, 'alice', 'secret123', ticket='old-ticket', credits=777, motto='Hello <b>motto</b>')
create_web_user(DB, 'banned_bob', 'bobpass99')
for n in ('carol', 'dave', 'erin'):
    create_web_user(DB, n, n + 'pass99')
sql(DB, "INSERT INTO users_bans (ban_type, banned_value, message, banned_until) "
        "SELECT 'USER_ID', id, 'spamming <script>', UNIX_TIMESTAMP()+3600 FROM users WHERE username='banned_bob'")

# HtmlUtil.escape + BBCode self-check (Java, against the built Kepler-Web classes)
r = subprocess.run([java_bin(), '-ea', '-cp', web_lib() + '/*', os.path.join(os.path.dirname(os.path.abspath(__file__)), 'SanitizeCheck.java')],
                   capture_output=True, text=True)
print(r.stdout)
check('SanitizeCheck.java (escape + BBCode XSS cases)', r.returncode == 0, r.stdout[-1500:] + r.stderr[-1500:])

try:
    with Server(DB) as game, WebServer(DB, rcon_port=game.rcon_port) as web:
        w = WebClient(web.port)

        r = w.get('/')
        check('GET / 200 with login form', r.status == 200 and '/account/submit" method="post"' in r.text, r)
        sc = r.headers.get('Set-Cookie', '')
        check('session cookie HttpOnly + SameSite=Lax', 'HTTPSESSID=' in sc and 'HTTPONLY' in sc.upper() and 'SAMESITE=LAX' in sc.upper(), sc)
        sid0 = w.cookie('HTTPSESSID')
        check('session id is 64 hex', bool(re.fullmatch('[0-9a-f]{64}', sid0 or '')), sid0)

        # negative: wrong password, unknown user, GET login
        r = w.post_form('/account/submit', {'username': 'alice', 'password': 'wrong'})
        check('wrong password -> redirect back to /', r.status == 302 and r.location.startswith('/?username=alice'), r)
        r = w.get('/')
        check('wrong password shows generic message', 'Incorrect username or password' in r.text, r.text[-500:])
        r = w.get('/me')
        check('/me after failed login redirects to /', r.status == 302 and r.location == '/', r)
        r = w.post_form('/account/submit', {'username': 'nobody', 'password': 'x'})
        r2 = w.get('/')
        check('unknown user -> same generic message', 'Incorrect username or password' in r2.text)
        r = w.get('/account/submit?username=alice&password=secret123')
        check('GET /account/submit does not log in', r.status == 302 and r.location == '/' and w.get('/me').status == 302, r)

        # reflected XSS via ?username=
        r = w.get('/?username=%22%3E%3Cscript%3Ealert(1)%3C/script%3E')
        check('username reflected escaped', r.status == 200 and '<script>alert(1)' not in r.text and '&quot;&gt;&lt;script&gt;' in r.text)

        # login
        r = w.post_form('/account/submit', {'username': 'alice', 'password': 'secret123'})
        check('login -> 302 /me', r.status == 302 and r.location == '/me', r)
        sid1 = w.cookie('HTTPSESSID')
        check('session id rotated on login', sid1 and sid1 != sid0)
        r = w.get('/me')
        check('/me 200 shows username', r.status == 200 and 'alice' in r.text, r)
        check('/me shows credits and escaped motto', '777' in r.text and 'Hello &lt;b&gt;motto&lt;/b&gt;' in r.text)

        # client page -> fresh SSO ticket in DB -> game login
        r = w.get('/client')
        m = re.search(r'sso\.ticket=([0-9a-f-]{36})"', r.text)
        check('/client 200 with sso ticket', r.status == 200 and m is not None, r)
        ticket = m.group(1) if m else ''
        db_ticket = sql(DB, 'SELECT sso_ticket FROM users WHERE id=%d' % uid).strip()
        check('ticket stored in users.sso_ticket', ticket and db_ticket == ticket, (ticket, db_ticket))
        check('client page uses loader settings', 'dcr/14.1_b8/habbo.dcr' in r.text and 'connection.info.port=12321' in r.text)
        r2 = w.get('/client')
        m2 = re.search(r'sso\.ticket=([0-9a-f-]{36})"', r2.text)
        check('new ticket on every /client visit', m2 and m2.group(1) != ticket)
        ticket = m2.group(1) if m2 else ticket
        c = V14Client().connect(port=game.port)
        try:
            pk = c.login_sso(ticket)
            check('v14 client logs in with web ticket (LOGIN 3)', find(pk, 3) is not None, summary(pk))
        except Exception as e:
            check('v14 client logs in with web ticket (LOGIN 3)', False, e)
        c.close()
        c = V14Client().connect(port=game.port)
        try:
            c.login_sso('old-ticket')
            check('old ticket no longer works', False)
        except Exception:
            check('old ticket no longer works', True)
        c.close()

        r = w.get('/components/updateHabboCount')
        check('updateHabboCount 200', r.status == 200, r)

        # logout: GET does nothing, POST logs out and rotates the id
        r = w.get('/account/logout')
        check('GET logout does not log out', r.status == 302 and w.get('/me').status == 200)
        r = w.post_form('/account/logout', {})
        check('POST logout 200', r.status == 200, r)
        sid2 = w.cookie('HTTPSESSID')
        check('session id rotated on logout', sid2 and sid2 != sid1)
        check('/me after logout -> /', w.get('/me').status == 302)
        check('/client after logout -> /', w.get('/client').status == 302)
        # the old (pre-logout) cookie must be dead too
        old = WebClient(web.port)
        r = old.get('/me', headers={'Cookie': 'HTTPSESSID=' + sid1})
        check('old session id is invalid after logout', r.status == 302 and r.location == '/', r)

        # banned user
        b = WebClient(web.port)
        r = b.post_form('/account/submit', {'username': 'banned_bob', 'password': 'bobpass99'})
        check('banned user sees ban page', r.status == 200 and 'spamming &lt;script&gt;' in r.text, r)
        check('banned user is not logged in', b.get('/me').status == 302)

        # throttle: 5 failures, then even the right password is refused
        t = WebClient(web.port)
        for i in range(5):
            t.post_form('/account/submit', {'username': 'alice', 'password': 'nope%d' % i})
        r = t.post_form('/account/submit', {'username': 'alice', 'password': 'secret123'})
        check('throttled after 5 failures', r.status == 302 and r.location.startswith('/?'), r)
        check('throttle message', 'Too many failed attempts' in t.get('/').text)

        # review fixes ----------------------------------------------------------------------------
        # alert shows once, then goes away (anonymous session, set "" instead of delete)
        a = WebClient(web.port)
        a.post_form('/account/submit', {'username': 'zed', 'password': 'bad'})
        r1, r2, r3 = a.get('/'), a.get('/'), a.get('/')
        check('fix: login alert shown once', 'Incorrect username or password' in r1.text and
              'Incorrect username or password' not in r2.text + r3.text)

        # throttle keyed by account: collation variant of a throttled name is refused too
        r = t.post_form('/account/submit', {'username': 'àlice', 'password': 'secret123'})
        check('fix: accent variant of throttled name refused', r.status == 302 and r.location.startswith('/?'), r)
        check('fix: accent variant shows throttle message', 'Too many failed attempts' in t.get('/').text)

        # throttle is atomic: 20 parallel wrong passwords -> exactly 5 real checks
        def wrong(i):
            c = WebClient(web.port)
            c.post_form('/account/submit', {'username': 'dave', 'password': 'nope%d' % i})
            return c.get('/').text
        with ThreadPoolExecutor(20) as ex:
            pages = list(ex.map(wrong, range(20)))
        n_checked = sum('Incorrect username or password' in p for p in pages)
        check('fix: parallel wrong logins checked at most 5 times', n_checked == 5, n_checked)
        r = WebClient(web.port).post_form('/account/submit', {'username': 'dave', 'password': 'davepass99'})
        check('fix: dave throttled after parallel burst', r.location.startswith('/?'), r)

        # unknown / overlong usernames are not throttled (map not touched) and never lock a real account
        r = WebClient(web.port).post_form('/account/submit', {'username': 'x' * 400, 'password': 'y'})
        check('fix: overlong username -> generic error', r.status == 302 and r.location.startswith('/?'), r)
        e = WebClient(web.port)
        r = e.post_form('/account/submit', {'username': 'erin', 'password': 'erinpass99'})
        check('fix: erin logs in normally', r.status == 302 and r.location == '/me', r)

        # logout under concurrent requests: old session id stays dead
        revived = 0
        for trial in range(5):
            cw = WebClient(web.port)
            cw.post_form('/account/submit', {'username': 'carol', 'password': 'carolpass99'})
            sid = cw.cookie('HTTPSESSID')
            stop = threading.Event()
            def hammer():
                h = WebClient(web.port)
                while not stop.is_set():
                    h.get('/me', headers={'Cookie': 'HTTPSESSID=' + sid})
            ts = [threading.Thread(target=hammer) for _ in range(8)]
            for th in ts: th.start()
            time.sleep(0.3)
            cw.post_form('/account/logout', {})
            time.sleep(0.3)
            stop.set()
            for th in ts: th.join()
            r = WebClient(web.port).get('/me', headers={'Cookie': 'HTTPSESSID=' + sid})
            if r.status == 200:
                revived += 1
        check('fix: logout not undone by in-flight requests (5 trials)', revived == 0, revived)

        # empty SSO ticket never logs in, even when a row still has sso_ticket = ''
        sql(DB, "UPDATE users SET sso_ticket = '' WHERE username = 'erin'")
        c = V14Client().connect(port=game.port)
        try:
            c.login_sso('')
            check('fix: empty SSO ticket kicked', False)
        except Exception:
            check('fix: empty SSO ticket kicked', True)
        c.close()

        # session cookie path traversal / forged ids
        x = WebClient(web.port)
        r = x.raw('GET', '/', headers={'Cookie': 'HTTPSESSID=../../etc/passwd'})
        sc = r.headers.get('Set-Cookie', '')
        newid = re.search('HTTPSESSID=([^;]*)', sc)
        check('forged session id replaced by a fresh one', r.status == 200 and newid and re.fullmatch('[0-9a-f]{64}', newid.group(1)), sc)
        r = x.raw('GET', '/me', headers={'Cookie': 'HTTPSESSID=' + 'a' * 64})
        check('unknown 64-hex session is not logged in', r.status == 302)
        r = x.raw('GET', '/../../etc/passwd')
        check('static path traversal -> 404', r.status == 404 and 'root:' not in r.text, r)
        r = x.raw('GET', '/%2e%2e/%2e%2e/etc/passwd')
        check('encoded path traversal -> 404', r.status == 404 and 'root:' not in r.text, r)
        r = x.raw('GET', '/%zz')
        check('broken escape -> 404', r.status == 404, r)
        r = x.raw('GET', '/does-not-exist')
        check('unknown page -> 404 page', r.status == 404 and '<html' in r.text.lower(), r)
        r = x.get('/?username=a..b')
        check('dots in query are fine', r.status == 200, r)

        # maintenance mode (settings table, Watchdog reloads every 30 s; restart not needed for check here)
        time.sleep(1)
        err = web.error_log()
        check('error.web.log empty', err == '', err[:3000])
        gerr = game.error_log()
        check('game error.log empty', gerr == '', gerr[:3000])
        print('web run dir:', web.dir)

    # maintenance mode: every page except /maintenance redirects there
    sql(DB, "UPDATE settings SET value='true' WHERE setting='maintenance'")
    with WebServer(DB) as web:
        m = WebClient(web.port)
        r = m.get('/me')
        check('maintenance: /me -> /maintenance', r.status == 302 and r.location == '/maintenance', r)
        r = m.get('/maintenance')
        check('maintenance page 200', r.status == 200 and 'Sorry!' in r.text, r)
        check('maintenance: error.web.log empty', web.error_log() == '', web.error_log()[:2000])
finally:
    drop_db(DB)

print('\n%d failure(s): %s' % (len(fails), fails))
sys.exit(1 if fails else 0)
