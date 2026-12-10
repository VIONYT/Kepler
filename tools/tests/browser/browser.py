#!/usr/bin/env python3
"""Real browser pass (Chromium via Playwright for Node, browser.js): the HTML forms of Kepler-Web driven like a user
(register, logout/login, /client, profile motto + password, purse voucher, homes, tag search, housekeeping with CSRF,
denied normal user), then the SSO ticket of /client against the DB and a v14 login with it. Exit 77 (skip) when
node, the playwright module or its Chromium is missing. Screenshots go to $KEPLER_TEST_SHOTS (else a temp dir)."""
import json, os, shutil, subprocess, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *
from v14client import run_root

HERE = os.path.dirname(os.path.abspath(__file__))


def node_env():
    env = dict(os.environ)
    try:  # a global `npm install -g playwright` is not on node's module path by default
        root = subprocess.run(['npm', 'root', '-g'], capture_output=True, text=True, timeout=30).stdout.strip()
        env['NODE_PATH'] = os.pathsep.join(p for p in (env.get('NODE_PATH'), root) if p)
    except (OSError, subprocess.TimeoutExpired):
        pass
    return env


def skip_reason():
    if not shutil.which('node'):
        return 'node not found'
    probe = "require('playwright').chromium.launch().then(b => b.close())"
    r = subprocess.run(['node', '-e', probe], capture_output=True, text=True, env=node_env(), timeout=120)
    return None if r.returncode == 0 else 'playwright/Chromium for node not usable: ' + (r.stderr.strip().splitlines() or ['?'])[-1]


reason = skip_reason()
if reason:
    print('SKIP browser test:', reason, '(npm install -g playwright && npx playwright install chromium)')
    sys.exit(77)

DB = DB_PREFIX + 'browser'
create_db(DB)
create_web_user(DB, 'staffer', 'staffpass1', rank=7)
friend = create_web_user(DB, 'friend', 'friendpass1')
room = create_flat(DB, friend, 'Ad room')
sql(DB, "INSERT INTO vouchers (voucher_code, credits, is_single_use, allow_new_users) VALUES ('BROWSER50', 50, 1, 1)")
shots = os.environ.get('KEPLER_TEST_SHOTS') or os.path.join(run_root(), 'shots')
os.makedirs(shots, exist_ok=True)

with Server(DB) as game:
    port = free_port()
    base = 'http://127.0.0.1:%d' % port
    with WebServer(DB, rcon_port=game.rcon_port, port=port, extra_env={
            'SITE_PATH': base, 'STATIC_CONTENT_PATH': base, 'REGISTRATION_CAPTCHA': 'false',
            'LOADER_GAME_PORT': str(game.port), 'LOADER_MUS_PORT': str(game.mus_port)}) as web:
        cfg = dict(base=base, shots=shots, newName='browsy', friend='friend', staff='staffer', staffPassword='staffpass1',
                   voucher='BROWSER50', voucherCredits=50, hk='/allseeingeye/hk', roomId=room, gamePort=game.port,
                   musPort=game.mus_port, dcr=sql(DB, "SELECT value FROM settings WHERE setting='loader.dcr'").strip())
        proc = subprocess.run(['node', os.path.join(HERE, 'browser.js'), json.dumps(cfg)], capture_output=True, text=True,
                              env=node_env(), timeout=600)
        lines = proc.stdout.splitlines()
        result = next((json.loads(l[7:]) for l in lines if l.startswith('RESULT ')), {})
        print('\n'.join(l for l in lines if not l.startswith('RESULT ')))
        if proc.stderr.strip():
            print(proc.stderr[-3000:])
        FAILS.extend(result.get('fails', ['browser.js']))
        check('browser.js finished (exit %d)' % proc.returncode, proc.returncode in (0, 1) and 'nav' in result)

        print('\nnavigations:', ', '.join('%s %s' % (s, p) for s, p in result.get('nav', [])))
        print('missing gallery/static paths (expected without web-gallery):', ', '.join(result.get('galleryMissing', [])))
        print('external hosts (blocked):', ', '.join(result.get('external', [])) or '-')

        # the /client ticket is in the DB and logs the new user into the game (female registration figure)
        uid, sex, figure, motto = sql(DB, "SELECT id, sex, figure, motto FROM users WHERE username='browsy'").split('\t')
        ticket = sql(DB, "SELECT sso_ticket FROM users WHERE id=%s" % uid).strip()
        check('/client SSO ticket = users.sso_ticket', ticket and ticket == result.get('ssoTicket'), (ticket, result.get('ssoTicket')))
        female = sql(DB, "SELECT value FROM settings WHERE setting='registration.figure.female'").strip()
        check('registered as girl: sex F, registration.figure.female', sex == 'F' and figure == female, (sex, figure))
        check('motto saved', motto.strip() == 'Browser motto', motto)
        c = V14Client().connect(port=game.port)
        try:
            c.login_sso(ticket)
            c.send(7)  # GET_INFO
            info = find(c.recv_all(), 5) or b''
            check('v14 login with the /client ticket -> USER_OBJECT of browsy', b'browsy' in info and female.encode() in info, info[:200])
        except Exception as e:
            check('v14 login with the /client ticket', False, e)
        c.close()
        check('ticket used up after the game login', sql(DB, "SELECT sso_ticket FROM users WHERE id=%s" % uid).strip() in ('', 'NULL'))

        n = lambda q: int(sql(DB, q).strip())
        check('voucher redeemed once (vouchers_history)', n("SELECT COUNT(*) FROM vouchers_history WHERE user_id=%s" % uid) == 1)
        check('HK: one published article, credits +100, ban removed, ad saved',
              n("SELECT COUNT(*) FROM site_articles WHERE is_published=1") == 1
              and n("SELECT credits FROM users WHERE id=%d" % friend) == 600
              and n("SELECT COUNT(*) FROM users_bans") == 0
              and n("SELECT COUNT(*) FROM rooms_ads WHERE room_id=%d AND image='https://example.com/ad2.png'" % room) == 1)
        time.sleep(1)
        check('error.web.log empty', web.error_log() == '', web.error_log()[-2000:])
        check('error.log (game) empty', game.error_log() == '', game.error_log()[-2000:])
print('screenshots:', shots)
done()
