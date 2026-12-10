#!/usr/bin/env python3
"""Races between website and hotel, decided by the unique keys of update.1.9: the same name registered at the same
moment (web + web, web + game REGISTER, different case) gives exactly one user; a multi-use voucher redeemed by the
same user on the website and in the hotel purse at the same moment is credited once; a single-use voucher redeemed by
three users at the same moment (hotel + 2x web) goes to exactly one. Habbo Club bought on the website and in the hotel
at the same moment (user online: the website refuses; user logging in: both count), and hotel purchases relative to
the database when the cached credits/club are stale (web change the hotel did not see), in both directions (catalogue,
tickets, poker entry: a player who cannot pay the entry is not dealt in)."""
import os, sys, threading, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_races'
ROUNDS = 6


def q(s):
    return sql(DB, s).strip()


def n(s):
    return int(q(s).split()[-1])


def parallel(*fns):
    """Run the functions in threads that start together; returns their results."""
    barrier, out = threading.Barrier(len(fns)), [None] * len(fns)

    def run(i, fn):
        barrier.wait()
        try:
            out[i] = fn()
        except Exception as e:  # a crash in a thread must fail the check, not hang
            out[i] = e
    threads = [threading.Thread(target=run, args=(i, fn)) for i, fn in enumerate(fns)]
    for t in threads:
        t.start()
    for t in threads:
        t.join(60)
    return out


def web_register(web, name, email):
    f = {'bean.avatarName': name, 'password': 'secret123', 'retypedPassword': 'secret123', 'bean.day': '5',
         'bean.month': '3', 'bean.year': '1990', 'bean.email': email, 'bean.retypedEmail': email, 'bean.gender': 'M', 'bean.termsOfServiceSelection': 'true'}
    r = WebClient(web.port).post_form('/register', f)
    if r.status == 302 and r.location == '/me':
        return 'ok'
    return 'taken' if 'A user with this name already exists.' in r.text.replace('&#39;', "'") else 'other: %r' % r


def game_connect(port):
    c = V14Client().connect(port=port)
    c.recv_all(0.5); c.send(206); c.recv_all(0.5); c.send(202); c.recv_all(0.5)
    return c


def game_register(c, name):
    """REGISTER (43) on a connection after the handshake; the server sends no answer, the result is read from the DB."""
    fields = [(2, name), (3, 'secret12'), (4, '1000118001270012900121001'), (5, 'M'), (7, name.lower() + '@example.org'), (8, '01.01.1990')]
    c.send(43, b''.join(b64(i, 2) + string(v) for i, v in fields))
    return 'sent'


def web_login(web, name):
    w = WebClient(web.port)
    r = w.post_form('/account/submit', {'username': name, 'password': 'secret123'})
    assert r.status == 302 and r.location == '/me', r
    return w


def web_redeem(w, code):
    r = w.post_form('/habblet/ajax/redeemvoucher', {'voucherCode': code})
    return 'ok' if 'you received' in r.text else ('error' if 'could not be found' in r.text else 'other: %s' % r.text[:300])


def hotel_redeem(c, code):
    c.send(129, body(code))
    for _ in range(50):
        pk = c.recv_all(0.2, max_time=0.5)
        if find(pk, 212) is not None:
            return 'ok'
        if find(pk, 213) is not None:
            return 'error'
    return 'no answer'


def web_club(w, option):
    t = w.post_form('/habboclub/habboclub_subscribe', {'optionNumber': str(option)}).text
    return 'ok' if 'Congratulations' in t else ('hotel' if 'leave the hotel' in t else ('credits' if 'enough credits' in t else 'other: %s' % t[:300]))


def hotel_club(c, choice):
    """SUBSCRIBE_CLUB (190); the server answers CREDIT_BALANCE (6) whether it bought or not. Returns the balance."""
    c.send(190, body('club_habbo', choice))
    pk = c.wait_for(6, timeout=5)
    return pk and pk.decode('latin-1').split('.')[0]


def wait_offline(uid):
    for _ in range(50):
        if n('SELECT is_online FROM users WHERE id=%d' % uid) == 0:
            return True
        time.sleep(0.1)
    return False


DAY = 86400
create_db(DB)
alice = create_web_user(DB, 'alice', 'secret123', credits=100, created_at='2020-01-01 00:00:00')
bob = create_web_user(DB, 'bob', 'secret123', credits=100, created_at='2020-01-01 00:00:00')
carol = create_web_user(DB, 'carol', 'secret123', credits=100, created_at='2020-01-01 00:00:00')
dave = create_web_user(DB, 'dave', 'secret123', credits=200, created_at='2020-01-01 00:00:00')
erin = create_web_user(DB, 'erin', 'secret123', credits=100, created_at='2020-01-01 00:00:00')
vals = []
for i in range(ROUNDS):
    vals += ["('MULTI%d', 10, 0, 1)" % i, "('SINGLE%d', 7, 1, 1)" % i]
sql(DB, 'INSERT INTO vouchers (voucher_code, credits, is_single_use, allow_new_users) VALUES ' + ', '.join(vals))
sql(DB, "INSERT INTO settings (setting, value) VALUES ('poker.entry.price', '10')")

try:
    with Server(DB) as game:
        sql(DB, "REPLACE INTO settings (setting, value) VALUES ('registration.captcha', 'false')")  # web creates it otherwise
        with WebServer(DB, rcon_port=game.rcon_port) as web:
            # ---- registration: several requests per name (other case, other email) at the same moment
            reg = lambda name, k: lambda: web_register(web, name, 'r%d.%s@example.com' % (k, name.lower()))
            for i in range(ROUNDS):
                names = ['webweb%d' % i, 'WebWeb%d' % i, 'WEBWEB%d' % i, 'wEBwEB%d' % i]
                res = parallel(*[reg(name, k) for k, name in enumerate(names)])
                check('4x web register webweb%d: one ok, rest "name taken"' % i, sorted(res) == ['ok', 'taken', 'taken', 'taken'], res)
                check('4x web register webweb%d: exactly one user' % i, n("SELECT COUNT(*) FROM users WHERE username='webweb%d'" % i) == 1)
            for i in range(ROUNDS):
                names = ['webgame%d' % i, 'WebGame%d' % i, 'WEBGAME%d' % i]
                gc = game_connect(game.port)
                res = parallel(*[reg(name, k) for k, name in enumerate(names)], lambda: game_register(gc, 'webGAME%d' % i))
                gc.recv_all(1.0)  # REGISTER has no answer: wait for the insert
                gc.close()
                check('3x web + game register webgame%d: web at most one ok, rest "name taken"' % i,
                      res[3] == 'sent' and res[:3].count('ok') <= 1 and res[:3].count('taken') + res[:3].count('ok') == 3, res)
                check('3x web + game register webgame%d: exactly one user' % i, n("SELECT COUNT(*) FROM users WHERE username='webgame%d'" % i) == 1,
                      q("SELECT id, username FROM users WHERE username='webgame%d'" % i))
            check('no orphan users_statistics rows', n('SELECT COUNT(*) FROM users_statistics WHERE user_id NOT IN (SELECT id FROM users)') == 0)

            # ---- vouchers: alice in the hotel and on the website at the same time
            c = V14Client().connect(port=game.port)
            c.login_sso('t-alice')
            c.recv_all(1.0)
            alices = [web_login(web, 'alice') for _ in range(3)]
            b, cw = web_login(web, 'bob'), web_login(web, 'carol')
            red = lambda w, code: lambda: web_redeem(w, code)
            for i in range(ROUNDS):
                res = parallel(lambda: hotel_redeem(c, 'MULTI%d' % i), *[red(w, 'MULTI%d' % i) for w in alices])
                check('multi-use MULTI%d by alice in hotel + 3x web: exactly one ok' % i, sorted(res) == ['error', 'error', 'error', 'ok'], res)
            check('multi-use: one history row per voucher', n("SELECT COUNT(*) FROM vouchers_history WHERE user_id=%d AND voucher_code LIKE 'MULTI%%'" % alice) == ROUNDS)
            check('multi-use: alice credited once per voucher', n('SELECT credits FROM users WHERE id=%d' % alice) == 100 + 10 * ROUNDS,
                  q('SELECT credits FROM users WHERE id=%d' % alice))
            check('multi-use vouchers kept', n("SELECT COUNT(*) FROM vouchers WHERE voucher_code LIKE 'MULTI%'") == ROUNDS)

            # ---- single-use: alice (hotel), bob and carol (web) at the same moment
            for i in range(ROUNDS):
                res = parallel(lambda: hotel_redeem(c, 'SINGLE%d' % i), red(b, 'SINGLE%d' % i), red(cw, 'SINGLE%d' % i))
                check('single-use SINGLE%d alice hotel + bob, carol web: exactly one ok' % i, sorted(res) == ['error', 'error', 'ok'], res)
            check('single-use: one history row per voucher', n("SELECT COUNT(*) FROM vouchers_history WHERE voucher_code LIKE 'SINGLE%'") == ROUNDS,
                  q("SELECT voucher_code, user_id FROM vouchers_history WHERE voucher_code LIKE 'SINGLE%'"))
            check('single-use vouchers all deleted', n("SELECT COUNT(*) FROM vouchers WHERE voucher_code LIKE 'SINGLE%'") == 0)
            total = n('SELECT SUM(credits) FROM users WHERE id IN (%d, %d, %d)' % (alice, bob, carol))
            check('credits granted exactly once per single-use voucher', total == 300 + 10 * ROUNDS + 7 * ROUNDS, total)
            check('history credits match the balances', total == 300 + n('SELECT SUM(credits_redeemed) FROM vouchers_history'), total)
            check('one transaction per redeem', n("SELECT COUNT(*) FROM users_transactions WHERE description LIKE 'Voucher %'") == 2 * ROUNDS)
            c.close()

            # ---- Habbo Club: dave online, web and hotel buy at the same moment -> the website refuses, the hotel buys
            c = V14Client().connect(port=game.port)
            c.login_sso('t-dave')
            c.recv_all(1.0)
            dw = web_login(web, 'dave')
            t0 = int(time.time())
            res = parallel(lambda: hotel_club(c, 1), lambda: web_club(dw, 1))
            exp = n('SELECT club_expiration FROM users WHERE id=%d' % dave)
            check('HC online: hotel buys, website refuses (in the hotel)', res == ['175', 'hotel'], res)
            check('HC online: 31 days, 25 credits', t0 + 31 * DAY <= exp <= int(time.time()) + 31 * DAY + 2
                  and n('SELECT credits FROM users WHERE id=%d' % dave) == 175, q('SELECT credits, club_expiration FROM users WHERE id=%d' % dave))
            # a web change the hotel did not see (bought during the hotel login, before is_online = 1): no RCON
            sql(DB, 'UPDATE users SET club_expiration = club_expiration + %d, credits = credits - 60 WHERE id=%d' % (93 * DAY, dave))
            exp = n('SELECT club_expiration FROM users WHERE id=%d' % dave)
            bal = hotel_club(c, 1)
            check('HC stale cache: hotel extends the stored expiry, not its cached one',
                  n('SELECT club_expiration FROM users WHERE id=%d' % dave) == exp + 31 * DAY, (exp, q('SELECT club_expiration FROM users WHERE id=%d' % dave)))
            check('HC stale cache: credits taken from the stored balance', bal == '90' and n('SELECT credits FROM users WHERE id=%d' % dave) == 90, bal)
            check('HC: one club_sofa gift (present) for the first subscription', n('SELECT COUNT(*) FROM items WHERE user_id=%d' % dave) == 1,
                  q('SELECT id, custom_data FROM items WHERE user_id=%d' % dave))
            sql(DB, 'UPDATE users SET credits = 10 WHERE id=%d' % dave)  # spent on the website, the hotel still thinks 90
            exp = n('SELECT club_expiration FROM users WHERE id=%d' % dave)
            items = n('SELECT COUNT(*) FROM items WHERE user_id=%d' % dave)
            bal = hotel_club(c, 1)
            check('HC stale cache, too few stored credits: refused, balance corrected', bal == '10' and n('SELECT credits FROM users WHERE id=%d' % dave) == 10
                  and n('SELECT club_expiration FROM users WHERE id=%d' % dave) == exp, bal)
            sql(DB, 'UPDATE users SET credits = 5 WHERE id=%d' % dave)
            c.send(100, b'x\rx\rx\rCF_20_moneybag\r\r0')
            pk = c.recv_all(1.0)
            check('catalogue with stale cached credits: NO_CREDITS, nothing delivered, never negative', find(pk, 68) is not None
                  and n('SELECT credits FROM users WHERE id=%d' % dave) == 5 and n('SELECT COUNT(*) FROM items WHERE user_id=%d' % dave) == items,
                  (summary(pk), q('SELECT credits FROM users WHERE id=%d' % dave)))
            # cached balance lower than the stored one (credits given while the hotel did not listen): the DB decides
            sql(DB, 'UPDATE users SET credits = 30 WHERE id=%d' % dave)
            c.send(100, b'x\rx\rx\rCF_20_moneybag\r\r0')
            bal = c.wait_for(6, timeout=5)
            pk = c.recv_all(1.0)
            check('catalogue with cached credits below the price but enough stored: bought, balance from the DB', bal is not None
                  and bal.startswith(b'10.') and find(pk, 68) is None and n('SELECT credits FROM users WHERE id=%d' % dave) == 10
                  and n('SELECT COUNT(*) FROM items WHERE user_id=%d' % dave) == items + 1, (bal, summary(pk)))
            # poker (entry price 10, settings above): sit down at a table in the poker hall
            c.enter_public_room(65)
            c.send(75, b64(8) + b64(4))
            board = c.wait_for(145, timeout=10)
            gid = board.decode('latin-1').split('\t')[0] if board else ''
            check('poker: table opens', gid != '', board)
            c.recv_all(1.0)
            sql(DB, 'UPDATE users SET credits = 5 WHERE id=%d' % dave)  # hotel still thinks 10
            c.send(117, '%s STARTOVER' % gid)
            pk = c.recv_all(1.5)
            check('poker: too few stored credits for the entry: NO_CREDITS, no cards, nothing taken', find(pk, 68) is not None
                  and not any(h == 144 and b'YOURCARDS' in bd for h, bd in pk) and n('SELECT credits FROM users WHERE id=%d' % dave) == 5,
                  (summary(pk), q('SELECT credits FROM users WHERE id=%d' % dave)))
            sql(DB, 'UPDATE users SET credits = 8 WHERE id=%d' % dave)  # hotel thinks 5, tickets cost 6
            c.send(105, vl64(2) + string('dave'))
            pk = c.recv_all(1.5)
            check('tickets with cached credits below the price but enough stored: bought', find(pk, 124) is not None and find(pk, 68) is None
                  and n('SELECT credits FROM users WHERE id=%d' % dave) == 2, (summary(pk), q('SELECT credits FROM users WHERE id=%d' % dave)))
            sql(DB, 'UPDATE users SET credits = 30 WHERE id=%d' % dave)  # hotel thinks 2
            c.send(117, '%s STARTOVER' % gid)
            pk = c.recv_all(1.5)
            check('poker: entry paid from the stored balance, cards dealt', any(h == 144 and b'YOURCARDS' in bd for h, bd in pk)
                  and find(pk, 68) is None and n('SELECT credits FROM users WHERE id=%d' % dave) == 20, (summary(pk), q('SELECT credits FROM users WHERE id=%d' % dave)))
            c.close()
            check('HC: logout does not write back cached club or credits', wait_offline(dave) and n('SELECT credits FROM users WHERE id=%d' % dave) == 20
                  and n('SELECT club_expiration FROM users WHERE id=%d' % dave) == exp)

            # ---- Habbo Club: erin buys on the website while logging in to the hotel and buying there: both count
            ew = web_login(web, 'erin')
            for i in range(ROUNDS):
                sql(DB, "UPDATE users SET credits = 100, club_expiration = 0, sso_ticket = 't-erin%d' WHERE id=%d" % (i, erin))
                gc = game_connect(game.port)

                def hotel():
                    time.sleep(0.04 * i)  # vary who comes first: web before, during or after the login
                    gc.send(204, string('t-erin%d' % i))
                    gc.wait_for(3, timeout=5)
                    return hotel_club(gc, 1)
                t0 = int(time.time())
                res = parallel(hotel, lambda: web_club(ew, 1))
                t1 = int(time.time())
                gc.close()
                k = 1 + (res[1] == 'ok')
                print('    HC login race %d: hotel balance %s, web %s' % (i, res[0], res[1]))
                exp, cred = n('SELECT club_expiration FROM users WHERE id=%d' % erin), n('SELECT credits FROM users WHERE id=%d' % erin)
                check('HC login race %d: hotel buys, website buys or refuses cleanly' % i, res[0] is not None and res[1] in ('ok', 'hotel'), res)
                check('HC login race %d: %d x 31 days and %d x 25 credits' % (i, k, k), cred == 100 - 25 * k
                      and t0 + 31 * DAY * k <= exp <= t1 + 31 * DAY * k + 2, (res, cred, exp - t0))
                check('HC login race %d: logged out' % i, wait_offline(erin))

            check('no game errors', game.error_log() == '', game.error_log())
            check('no web errors', web.error_log() == '', web.error_log())
finally:
    drop_db(DB)
done()
