#!/usr/bin/env python3
"""Kepler-Web registration e2e: form, captcha, validation, duplicate/invalid names, account -> game login,
disabled registration."""
import glob, gzip, html, json, os, re, subprocess, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_register'
fails = []

def check(name, cond, info=''):
    print('%-62s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else str(info)[:400]))
    if not cond:
        fails.append(name)

def captcha(web, w):
    r = w.get('/captcha.jpg?t=%d' % time.time())
    assert r.status == 200 and r.body[:8] == b'\x89PNG\r\n\x1a\n', r
    sid = w.cookie('HTTPSESSID')
    data = json.loads(gzip.decompress(open(os.path.join(web.dir, 'tmp', sid), 'rb').read()))
    return data['captcha-text'], r

def form(name='newbie1', email='newbie1@example.com', password='secret123', gender='M', **over):
    f = {'bean.avatarName': name, 'password': password, 'retypedPassword': password, 'bean.day': '5',
         'bean.month': '3', 'bean.year': '1990', 'bean.email': email, 'bean.retypedEmail': email,
         'bean.gender': gender, 'bean.termsOfServiceSelection': 'true'}
    f.update(over)
    return f

def users():
    return int(sql(DB, 'SELECT COUNT(*) FROM users').strip())

def register(web, w, **kw):
    code, _ = captcha(web, w)
    f = form(**kw)
    f.setdefault('bean.captchaResponse', code.upper())   # case-insensitive
    return unescaped(w.post_form('/register', f))

def unescaped(r):
    r.text = html.unescape(r.text)
    return r

create_db(DB)
create_web_user(DB, 'existing', 'secret123')
sql(DB, "UPDATE users SET email='taken@example.com' WHERE username='existing'")

try:
    with Server(DB) as game, WebServer(DB, rcon_port=game.rcon_port) as web:
        w = WebClient(web.port)

        r = w.get('/register')
        check('GET /register 200 with form', r.status == 200 and 'action="http://localhost:8080/register"' in r.text
              and 'name="bean.avatarName"' in r.text and 'captcha.jpg' in r.text and '<option value="%d">' % time.localtime().tm_year in r.text, r)
        code, rc = captcha(web, w)
        check('captcha.jpg is a no-store PNG', rc.headers.get('Content-Type', '').startswith('image/png') and rc.headers.get('Cache-Control') == 'no-store', rc.headers)
        check('captcha text 6 chars', re.fullmatch('[a-z2-9]{6}', code) is not None, code)

        n = users()
        # captcha: wrong code, then the right code of the same image (one try per image)
        r = unescaped(w.post_form('/register', dict(form(), **{'bean.captchaResponse': 'wrong'})))
        check('wrong captcha -> 200 with error, no user', r.status == 200 and "isn't right" in r.text and users() == n, r)
        check('form keeps name/email after error', 'value="newbie1"' in r.text and 'value="newbie1@example.com"' in r.text)
        r = unescaped(w.post_form('/register', dict(form(), **{'bean.captchaResponse': code})))
        check('captcha code is single use', r.status == 200 and "isn't right" in r.text and users() == n, r)
        r = unescaped(w.post_form('/register', form()))
        check('missing captcha -> error', r.status == 200 and "isn't right" in r.text and users() == n)

        # invalid names (server APPROVENAME rules) + reflected value escaped
        for bad, msg in [('', 'Please enter a name'), ('a b', 'not allowed'), ('<script>x', 'not allowed'),
                         ('MOD-Peter', 'not allowed'), ('x' * 17, 'too long'), ('existing', 'already exists'),
                         ('EXISTING', 'already exists')]:
            r = register(web, w, name=bad)
            check('invalid name %r -> %s' % (bad[:10], msg), r.status == 200 and msg in r.text and users() == n, r.text[r.text.find('name-error-box'):][:300])
        code, _ = captcha(web, w)
        r = w.post_form('/register', form(name='"><script>alert(1)</script>', **{'bean.captchaResponse': code}))
        check('reflected name escaped', '<script>alert(1)' not in r.text and '&quot;&gt;&lt;script&gt;' in r.text)

        # other fields
        cases = [({'retypedPassword': 'secret124'}, 'do not match'), ({'password': 'abc1', 'retypedPassword': 'abc1'}, 'at least six'),
                 ({'password': 'abcdefgh', 'retypedPassword': 'abcdefgh'}, 'number or special'),
                 ({'password': 'x' * 33 + '1', 'retypedPassword': 'x' * 33 + '1'}, '32 characters'),
                 ({'name': 'pass1word', 'password': 'Pass1Word', 'retypedPassword': 'Pass1Word'}, "can't be your name"),
                 ({'bean.day': '31', 'bean.month': '2'}, 'valid date of birth'), ({'bean.year': '2999'}, 'valid date of birth'),
                 ({'bean.day': 'x'}, 'valid date of birth'),
                 ({'email': 'notanemail'}, 'valid email'), ({'bean.retypedEmail': 'other@example.com'}, "don't match"),
                 ({'email': 'TAKEN@example.com'}, 'already used'), ({'gender': 'X'}, 'boy or a girl'),
                 ({'bean.termsOfServiceSelection': ''}, 'accept the terms')]
        for over, msg in cases:
            kw = {k: v for k, v in over.items() if k in ('name', 'email', 'password', 'gender')}
            extra = {k: v for k, v in over.items() if k not in kw}
            r = register(web, w, **kw, **extra)
            check('invalid %s -> %s' % (list(over)[0], msg), r.status == 200 and msg in r.text and users() == n, r.text[:0] + str(r.status))

        # review: a taken email is not revealed without a correct captcha
        code, _ = captcha(web, w)
        r = unescaped(w.post_form('/register', form(email='taken@example.com', **{'bean.captchaResponse': 'wrong'})))
        check('fix: wrong captcha does not reveal a taken email', r.status == 200 and "isn't right" in r.text and 'already used' not in r.text, r.status)
        r = unescaped(w.post_form('/register', form(email='taken@example.com')))
        check('fix: no captcha does not reveal a taken email', r.status == 200 and 'already used' not in r.text, r.status)
        # review: Kelvin sign (U+212A) lowercases to 'k' and passed APPROVENAME's ASCII check
        r = register(web, w, name='\u212aelvintest', email='kelvin@example.com')
        check('fix: Kelvin sign name rejected', r.status == 200 and 'not allowed' in r.text and users() == n, r.status)
        r = w.post_form('/habblet/ajax/namecheck', {'name': '\u212aelvintest'})
        check('fix: namecheck rejects Kelvin sign', 'not allowed' in json.loads(r.text)['registration_name'], r.text)

        # name check habblet
        r = w.post_form('/habblet/ajax/namecheck', {'name': 'Existing'})
        check('namecheck taken', 'already exists' in r.headers.get('X-JSON', '') and json.loads(r.text)['registration_name'].startswith('A user'), r.headers)
        r = w.post_form('/habblet/ajax/namecheck', {'name': 'freename'})
        check('namecheck free', json.loads(r.headers.get('X-JSON', '{}')).get('registration_name') == '', r.headers)
        r = w.post_form('/habblet/ajax/namecheck', {'name': '"}<x>'})
        check('namecheck invalid chars -> valid JSON', 'not allowed' in json.loads(r.text)['registration_name'])

        # GET with parameters never registers
        r = w.get('/register?bean.avatarName=getuser&password=secret123')
        check('GET does not register', r.status == 200 and users() == n)

        # success
        sid0 = w.cookie('HTTPSESSID')
        r = register(web, w)
        check('valid registration -> 302 /me', r.status == 302 and r.location == '/me', r)
        check('session rotated', w.cookie('HTTPSESSID') != sid0)
        row = sql(DB, "SELECT id, figure, sex, birthday, email, credits, rank, password, motto, pool_figure FROM users WHERE username='newbie1'").rstrip('\n').split('\t')
        check('user row complete', len(row) == 10 and row[1] == '1000118001270012900121001' and row[2] == 'M' and row[3] == '05.03.1990'
              and row[4] == 'newbie1@example.com' and row[5] == '200' and row[6] == '1', row)
        check('password is Argon2', row[7].startswith('$argon2'), row[7][:10])
        uid = int(row[0])
        check('fix: sso_ticket is NULL after web registration', sql(DB, 'SELECT sso_ticket IS NULL FROM users WHERE id=%d' % uid).strip() == '1')
        check('fix: registration logs the IP', sql(DB, 'SELECT ip_address FROM users_ip_logs WHERE user_id=%d' % uid).split() == ['127.0.0.1'])
        c = V14Client().connect(port=game.port)
        try:
            pk = c.login_sso('')
            check('fix: empty SSO ticket does not log in', find(pk, 3) is None, summary(pk))
        except RuntimeError as e:   # login_sso raises when no LOGIN(3) came back
            check('fix: empty SSO ticket does not log in', 'SSO login failed' in str(e), e)
        c.close()
        r = w.get('/me')
        check('/me shows the new user', r.status == 200 and 'newbie1' in r.text, r)
        r = w.get('/register')
        check('logged in /register -> /me', r.status == 302 and r.location == '/me', r)

        # game login with the web ticket and with the password
        r = w.get('/client')
        m = re.search(r'sso\.ticket=([0-9a-f-]{36})"', r.text)
        c = V14Client().connect(port=game.port)
        try:
            pk = c.login_sso(m.group(1) if m else 'none')
            check('v14 client logs in with the new account (SSO)', find(pk, 3) is not None, summary(pk))
        except Exception as e:
            check('v14 client logs in with the new account (SSO)', False, e)
        c.close()
        c = V14Client().connect(port=game.port)
        try:
            pk = c.login_password('newbie1', 'secret123')
            check('v14 client logs in with name + password', find(pk, 3) is not None, summary(pk))
        except Exception as e:
            check('v14 client logs in with name + password', False, e)
        c.close()

        # girl + duplicate after logout
        w.post_form('/account/logout', {})
        w2 = WebClient(web.port)
        r = register(web, w2, name='Newbie1', email='other1@example.com')
        check('duplicate name (other case) rejected', r.status == 200 and 'already exists' in r.text, r.status)
        r = register(web, w2, name='girl.1', email='Newbie1@Example.com')
        check('duplicate email (other case) rejected', r.status == 200 and 'already used' in r.text, r.status)
        r = register(web, w2, name='girl.1', email='girl1@example.com', gender='F', password='p@ss w0rd&<>')
        row = sql(DB, "SELECT figure, sex FROM users WHERE username='girl.1'").strip().split('\t')
        check('girl registration uses female figure', r.status == 302 and row == ['5150160001700017250163001', 'F'], (r, row))
        w3 = WebClient(web.port)
        r = w3.post_form('/account/submit', {'username': 'girl.1', 'password': 'p@ss w0rd&<>'})
        check('web login with special-char password', r.status == 302 and r.location == '/me', r)

        # review: IP bans cover the website (registration and web login of an account without IP log)
        create_web_user(DB, 'noiplog', 'secret123')
        sql(DB, "INSERT INTO users_bans (ban_type, banned_value, message, banned_until) VALUES ('IP_ADDRESS', '127.0.0.1', 'ip <ban>', UNIX_TIMESTAMP()+3600)")
        n = users()
        wb = WebClient(web.port)
        r = register(web, wb, name='evader1', email='evader1@example.com')
        check('fix: IP-banned registration shows ban page', r.status == 200 and 'ip <ban>' in r.text and users() == n, r.status)
        r = unescaped(wb.post_form('/register', dict(form(name='evader2', email='evader2@example.com'), **{'bean.captchaResponse': captcha(web, wb)[0]}),
                                   headers={'X-Real-IP': '10.9.9.9', 'X-Forwarded-For': '10.9.9.9'}))
        check('fix: spoofed X-Real-IP ignored without trusted.proxies', r.status == 200 and 'ip <ban>' in r.text and users() == n, r.status)
        nid = sql(DB, "SELECT id FROM users WHERE username='noiplog'").strip()
        r = unescaped(WebClient(web.port).post_form('/account/submit', {'username': 'noiplog', 'password': 'secret123'}))
        check('fix: web login logs IP and shows IP ban', r.status == 200 and 'ip <ban>' in r.text
              and sql(DB, 'SELECT ip_address FROM users_ip_logs WHERE user_id=' + nid).split() == ['127.0.0.1'], r.status)
        sql(DB, "DELETE FROM users_bans")
        r = unescaped(WebClient(web.port).post_form('/account/submit', {'username': 'noiplog', 'password': 'secret123'}))
        check('fix: same IP not logged twice', r.status == 302 and sql(DB, 'SELECT COUNT(*) FROM users_ip_logs WHERE user_id=' + nid).strip() == '1', r.status)
        check('no web errors', web.error_log() == '', web.error_log())
        check('no game errors', game.error_log() == '', game.error_log())

    # disabled registration
    sql(DB, "UPDATE settings SET value='true' WHERE setting='registration.disabled'")
    with WebServer(DB) as web:
        w = WebClient(web.port)
        n = users()
        r = w.get('/register')
        check('disabled: GET shows disabled page', r.status == 200 and 'Registration is currently disabled' in r.text and 'bean.avatarName' not in r.text, r)
        r = w.post_form('/register', dict(form(name='late1', email='late@example.com'), **{'bean.captchaResponse': 'x'}))
        check('disabled: POST creates nothing', r.status == 200 and 'currently disabled' in r.text and users() == n, r)
        check('no web errors (disabled)', web.error_log() == '', web.error_log())

    # captcha off
    sql(DB, "UPDATE settings SET value='false' WHERE setting='registration.disabled'")
    sql(DB, "UPDATE settings SET value='false' WHERE setting='registration.captcha'")
    with WebServer(DB) as web:
        w = WebClient(web.port)
        r = w.get('/register')
        check('captcha off: no captcha field', r.status == 200 and 'captcha.jpg' not in r.text)
        r = w.post_form('/register', form(name='nocap1', email='nocap@example.com'))
        check('captcha off: registers', r.status == 302 and r.location == '/me', r)
        check('no web errors (captcha off)', web.error_log() == '', web.error_log())

    # trusted proxy: X-Real-IP / last X-Forwarded-For entry are used
    sql(DB, "INSERT INTO users_bans (ban_type, banned_value, message, banned_until) VALUES ('IP_ADDRESS', '10.1.1.1', 'proxied ban', UNIX_TIMESTAMP()+3600)")
    with WebServer(DB, extra_env={'TRUSTED_PROXIES': '192.0.2.1, 127.0.0.1'}) as web:
        w = WebClient(web.port)
        n = users()
        r = unescaped(w.post_form('/register', form(name='proxied1', email='proxied1@example.com'), headers={'X-Forwarded-For': '10.0.0.5, 10.1.1.1'}))
        check('fix: trusted proxy: banned X-Forwarded-For client blocked', r.status == 200 and 'proxied ban' in r.text and users() == n, r.status)
        r = w.post_form('/register', form(name='proxied1', email='proxied1@example.com'), headers={'X-Real-IP': '10.2.2.2', 'X-Forwarded-For': '10.1.1.1'})
        uid = sql(DB, "SELECT id FROM users WHERE username='proxied1'").strip()
        check('fix: trusted proxy: X-Real-IP is logged', r.status == 302 and uid and sql(DB, 'SELECT ip_address FROM users_ip_logs WHERE user_id=' + uid).split() == ['10.2.2.2'], r)
        check('no web errors (proxy)', web.error_log() == '', web.error_log())
finally:
    drop_db(DB)

print('\n%d failure(s): %s' % (len(fails), fails) if fails else '\nALL OK')
sys.exit(1 if fails else 0)
