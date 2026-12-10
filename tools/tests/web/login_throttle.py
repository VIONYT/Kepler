#!/usr/bin/env python3
"""Failed-login throttle in the database (users_login_attempts): 5 per account and IP, 50 per account in 15 minutes.
Holds across a web restart, another IP is not blocked by the per-IP limit, success after the window (timestamps moved
back in the table), the per-account limit, the game server's password login (TRY_LOGIN) shares the counters, and
expired rows are deleted by the web Watchdog."""
import os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_login_throttle'
create_db(DB)
alice = create_web_user(DB, 'alice', 'secret123')
bob = create_web_user(DB, 'bob', 'bobpass99')
ENV = {'TRUSTED_PROXIES': '127.0.0.1'}  # X-Real-IP sets the client IP


def q(s):
    return sql(DB, s).strip().split('\n')[-1].strip()


def login(port, user, password, ip=None):
    """Web login; returns 'ok', 'throttled' or 'wrong'."""
    w = WebClient(port)
    r = w.post_form('/account/submit', {'username': user, 'password': password}, headers={'X-Real-IP': ip} if ip else None)
    if r.location == '/me':
        return 'ok'
    return 'throttled' if 'Too many failed attempts' in w.get('/').text else 'wrong'


def game_login(game, user, password):
    return find(V14Client().connect(port=game.port).login_password(user, password), 3) is not None


with Server(DB) as game:
    with WebServer(DB, rcon_port=game.rcon_port, extra_env=ENV) as web:
        res = [login(web.port, 'alice', 'bad%d' % i, '10.0.0.1') for i in range(5)]
        check('5 wrong passwords: generic message', res == ['wrong'] * 5, res)
        check('6th attempt with the right password is throttled', login(web.port, 'alice', 'secret123', '10.0.0.1') == 'throttled')
        check('counters stored in the table (refused attempt not counted for the account)', q("SELECT CONCAT(attempts, '|', (SELECT attempts FROM users_login_attempts WHERE user_id=%d AND ip_address=''))"
                                               " FROM users_login_attempts WHERE user_id=%d AND ip_address='10.0.0.1'" % (alice, alice)) == '6|5')
        check('unknown user creates no row', login(web.port, 'nobody', 'x', '10.0.0.1') == 'wrong' and
              q("SELECT COUNT(*) FROM users_login_attempts WHERE user_id NOT IN (%d)" % alice) == '0')

    # stale row of another account: the Watchdog deletes it on its first run
    sql(DB, "INSERT INTO users_login_attempts VALUES (%d, '10.9.9.9', 3, UNIX_TIMESTAMP() - 901)" % bob)
    with WebServer(DB, rcon_port=game.rcon_port, extra_env=ENV) as web:
        check('after a web restart: still throttled', login(web.port, 'alice', 'secret123', '10.0.0.1') == 'throttled')
        check('other IP is not blocked by the per-IP limit', login(web.port, 'alice', 'secret123', '10.0.0.2') == 'ok')
        sql(DB, "UPDATE users_login_attempts SET window_start = window_start - 900 WHERE user_id=%d" % alice)
        check('after the window: right password works again', login(web.port, 'alice', 'secret123', '10.0.0.1') == 'ok')
        check('success resets the account+IP counter only', q("SELECT GROUP_CONCAT(ip_address, ':', attempts) FROM users_login_attempts WHERE user_id=%d" % alice) == ':1')
        check('Watchdog deleted the expired row', q("SELECT COUNT(*) FROM users_login_attempts WHERE user_id=%d" % bob) == '0')

        # per-account limit (distributed guessing): 50 attempts from any IPs
        sql(DB, "UPDATE users_login_attempts SET attempts = 50 WHERE user_id=%d AND ip_address=''" % alice)
        check('per-account limit: 51st attempt throttled from a fresh IP', login(web.port, 'alice', 'secret123', '10.0.0.3') == 'throttled')
        sql(DB, "DELETE FROM users_login_attempts WHERE user_id=%d" % alice)

        # the game server's password login shares the counters (game client and web both from 127.0.0.1)
        check('game: right password logs in', game_login(game, 'bob', 'bobpass99'))
        for i in range(5):
            game_login(game, 'bob', 'nope%d' % i)
        check('game: 5 wrong TRY_LOGINs counted', q("SELECT attempts FROM users_login_attempts WHERE user_id=%d AND ip_address='127.0.0.1'" % bob) == '5')
        check('game: right password throttled after 5 failures', not game_login(game, 'bob', 'bobpass99'))
        check('web from the same IP throttled by game failures', login(web.port, 'bob', 'bobpass99') == 'throttled')
        check('web from another IP works', login(web.port, 'bob', 'bobpass99', '10.0.0.4') == 'ok')
        sql(DB, "UPDATE users_login_attempts SET window_start = window_start - 900 WHERE user_id=%d" % bob)
        check('game: login works after the window', game_login(game, 'bob', 'bobpass99'))

        # one IP must not lock the account: attempts refused by the per-IP limit do not count for the account
        sql(DB, "DELETE FROM users_login_attempts WHERE user_id=%d" % bob)
        for i in range(55):
            login(web.port, 'bob', 'bad%d' % i, '6.6.6.6')
        check('one IP: 55 wrong logins add only 5 to the account', q("SELECT attempts FROM users_login_attempts WHERE user_id=%d AND ip_address=''" % bob) == '5')
        check('one IP cannot lock the account: web from another IP works', login(web.port, 'bob', 'bobpass99', '10.0.0.5') == 'ok')
        check('one IP cannot lock the account: game password login works', game_login(game, 'bob', 'bobpass99'))

        # unknown name: TRY_LOGIN gives "Login incorrect" without a password check (no unthrottled guesses)
        check('game: unknown user rejected', not game_login(game, 'nobody', 'x'))
        check('game: name in other case still logs in (getId follows the collation)', game_login(game, 'BOB', 'bobpass99'))
        check('no errors in the web log', web.error_log() == '', web.error_log()[-1500:])
done()
