#!/usr/bin/env python3
"""Races in the hotel alone, decided by the unique keys of update.1.9: two REGISTER (43) of the same name (other case)
at the same moment give exactly one user; a single-use voucher redeemed by two users in the purse at the same moment
goes to exactly one. Website + hotel races are in web/races.py."""
import os, sys, threading
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

db = DB_PREFIX + 'races'
ROUNDS = 6
q = lambda s: sql(db, s).strip()


def parallel(*fns):
    barrier, out = threading.Barrier(len(fns)), [None] * len(fns)

    def run(i, fn):
        barrier.wait()
        try:
            out[i] = fn()
        except Exception as e:
            out[i] = e
    threads = [threading.Thread(target=run, args=(i, fn)) for i, fn in enumerate(fns)]
    for t in threads:
        t.start()
    for t in threads:
        t.join(60)
    return out


def connect(port):
    c = V14Client().connect(port=port)
    c.recv_all(0.5); c.send(206); c.recv_all(0.5); c.send(202); c.recv_all(0.5)
    return c


def register(c, name):
    fields = [(2, name), (3, 'secret12'), (4, '1000118001270012900121001'), (5, 'M'), (7, 'x@example.org'), (8, '01.01.1990')]
    c.send(43, b''.join(b64(i, 2) + string(v) for i, v in fields))
    return 'sent'


def redeem(c, code):
    c.send(129, body(code))
    for _ in range(50):
        pk = c.recv_all(0.2, max_time=0.5)
        if find(pk, 212) is not None:
            return 'ok'
        if find(pk, 213) is not None:
            return 'error'
    return 'no answer'


create_db(db)
alice = create_user(db, 'alice', 'tA', credits=100)
bob = create_user(db, 'bob', 'tB', credits=100)
sql(db, 'INSERT INTO vouchers (voucher_code, credits, is_single_use, allow_new_users) VALUES ' +
    ', '.join("('ONCE%d', 5, 1, 1)" % i for i in range(ROUNDS)))

with Server(db) as srv:
    for i in range(ROUNDS):
        c1, c2 = connect(srv.port), connect(srv.port)
        parallel(lambda: register(c1, 'twin%d' % i), lambda: register(c2, 'TWIN%d' % i))
        c1.recv_all(1.0); c2.recv_all(0.2)
        c1.close(); c2.close()
        check('game+game REGISTER twin%d: exactly one user' % i, q("SELECT COUNT(*) FROM users WHERE username='twin%d'" % i) == '1',
              q("SELECT id, username FROM users WHERE username='twin%d'" % i))
    check('registered user can log in by password', find(V14Client().connect(port=srv.port).login_password('twin0', 'secret12'), 3) is not None)

    ca, cb = V14Client().connect(port=srv.port), V14Client().connect(port=srv.port)
    ca.login_sso('tA'); cb.login_sso('tB')
    ca.recv_all(0.5); cb.recv_all(0.5)
    for i in range(ROUNDS):
        res = parallel(lambda: redeem(ca, 'ONCE%d' % i), lambda: redeem(cb, 'ONCE%d' % i))
        check('single-use ONCE%d by alice + bob: exactly one ok' % i, sorted(res) == ['error', 'ok'], res)
    ca.close(); cb.close()
    check('single-use: one history row per voucher', q("SELECT COUNT(*) FROM vouchers_history") == str(ROUNDS), q('SELECT * FROM vouchers_history'))
    check('single-use: credited once per voucher', q('SELECT SUM(credits) FROM users WHERE id IN (%d, %d)' % (alice, bob)) == str(200 + 5 * ROUNDS))
    check('single-use vouchers deleted', q('SELECT COUNT(*) FROM vouchers') == '0')
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
