#!/usr/bin/env python3
"""User settings: is_online (login/logout/startup reset), online_status_visible (follow says offline), trade_enabled
and trade_ban_expiration block TRADE_OPEN, users_transactions for purchases, gifts and voucher credits."""
import os, re, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

db = DB_PREFIX + 'user_settings'
create_db(db)
a = create_user(db, 'alice', 'tA', credits=100)
b = create_user(db, 'bob', 'tB', credits=100, trade_enabled=0, online_status_visible=0)
c3 = create_user(db, 'carol', 'tC', credits=100)
sql(db, "REPLACE INTO settings (setting, value) VALUES ('max.connections.per.ip', '10')")
sql(db, "UPDATE rooms_categories SET allow_trading = 1 WHERE id = 2")
sql(db, "INSERT INTO messenger_friends (from_id, to_id) VALUES (%d,%d),(%d,%d),(%d,%d),(%d,%d)" % (a, b, b, a, a, c3, c3, a))
sql(db, "INSERT INTO vouchers (voucher_code, credits) VALUES ('CRED10', 10)")
sql(db, "UPDATE users SET is_online = 1 WHERE id = %d" % c3)  # stale flag from a crash
room = create_flat(db, a, 'trade room')
q = lambda s: sql(db, s).strip()

def instance_of(pk, name):
    for h, x in pk:
        m = re.search(r'i:(\d+)\ra:\d+\rn:' + name + r'\r', x.decode('latin-1'))
        if m:
            return m.group(1)
    return ''

with Server(db) as srv:
    check('is_online reset on server start', q("SELECT is_online FROM users WHERE id=%d" % c3) == '0')
    A = V14Client().connect(port=srv.port); A.login_sso('tA')
    B = V14Client().connect(port=srv.port); B.login_sso('tB')
    C = V14Client().connect(port=srv.port); C.login_sso('tC')
    check('is_online set on login', q("SELECT is_online FROM users WHERE id=%d" % a) == '1')

    A.send(262, body(b)); e1 = A.wait_for(349)
    A.send(262, body(c3)); e2 = A.wait_for(349)
    e1, e2 = (Reader(e1).int() if e1 else None), (Reader(e2).int() if e2 else None)
    check('follow hidden bob -> offline (1), carol on hotel view (2)', (e1, e2) == (1, 2), (e1, e2))

    A.send(100, b'x\rx\rx\rCF_20_moneybag\r\r0'); A.recv_all()
    check('purchase takes 20 credits', q("SELECT credits FROM users WHERE id=%d" % a) == '80')
    check('purchase transaction logged', q("SELECT COUNT(*) FROM users_transactions WHERE user_id=%d AND credit_cost=20 AND item_id<>''" % a) == '1',
          q("SELECT * FROM users_transactions"))
    A.send(100, b'x\rx\rx\rCF_20_moneybag\r\r1\rbob\rhi'); A.recv_all()
    check('gift takes 20 credits and is logged', q("SELECT credits FROM users WHERE id=%d" % a) == '60' and
          q("SELECT COUNT(*) FROM users_transactions WHERE description LIKE 'Gift%'") == '1', q("SELECT * FROM users_transactions"))
    A.send(129, body('CRED10')); A.recv_all()
    check('voucher credits logged', q("SELECT COUNT(*) FROM users_transactions WHERE user_id=%d AND credit_cost=10" % a) == '1')

    A.enter_flat(room); B.enter_flat(room); C.enter_flat(room)
    pk = A.recv_all()
    bi, ci = instance_of(pk, 'bob'), instance_of(pk, 'carol')
    check('bob and carol in the room', bi and ci, summary(pk))
    A.send(71, bi.encode()); pk = A.recv_all()
    alert = find(pk, 139)
    check('trade with bob (trade_enabled=0) refused with ALERT', alert is not None and b'cannot trade' in alert and not find(pk, 108), summary(pk))
    sql(db, "UPDATE users SET trade_ban_expiration = UNIX_TIMESTAMP() + 3600 WHERE id=%d" % c3)
    A.send(71, ci.encode()); pk = A.recv_all()
    check('trade with banned carol refused', find(pk, 139) is not None and not find(pk, 108), summary(pk))
    sql(db, "UPDATE users SET trade_ban_expiration = UNIX_TIMESTAMP() - 10 WHERE id=%d" % c3)
    A.send(71, ci.encode()); pk = A.recv_all()
    check('trade ban expired -> TRADE_ITEMS', find(pk, 108) is not None, summary(pk))

    A.close(); B.close(); C.close(); time.sleep(2)
    check('is_online cleared on logout', q("SELECT SUM(is_online) FROM users") == '0')
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
