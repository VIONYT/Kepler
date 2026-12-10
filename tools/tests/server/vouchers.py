#!/usr/bin/env python3
"""Vouchers (REDEEM_VOUCHER 129): credits, single use, allow_new_users (213, v14 has no text for it), item vouchers, multi use, expired, unknown."""
import os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "harness"))
from v14client import *

db = DB_PREFIX + 'vouchers'
create_db(db)
uid = create_user(db, 'alice', 'tA', credits=100)
sql(db, "INSERT INTO vouchers (voucher_code, credits, is_single_use, allow_new_users) VALUES "
        "('CRED', 10, 1, 1), ('NEWONLY', 5, 1, 0), ('MULTI', 0, 0, 1), ('OLD', 1, 1, 1)")
sql(db, "INSERT INTO vouchers_items VALUES ('MULTI', 'CF_50_goldbar'), ('NEWONLY', 'CF_20_moneybag')")
sql(db, "UPDATE vouchers SET expiry_date = NOW() - INTERVAL 1 DAY WHERE voucher_code = 'OLD'")
q = lambda s: sql(db, s).strip()

with Server(db) as srv:
    c = V14Client().connect(port=srv.port); c.login_sso('tA'); c.recv_all(1.5)
    def redeem(code):
        c.send(129, body(code)); return c.recv_all(1.5)
    pk = redeem('CRED')
    check('CRED -> VOUCHER_REDEEM_OK + credits 110', find(pk, 212) is not None and readable(find(pk, 6) or b'').startswith('110'), summary(pk))
    pk = redeem('CRED')
    check('CRED again -> VOUCHER_REDEEM_ERROR', find(pk, 213) is not None and find(pk, 212) is None, summary(pk))
    pk = redeem('NEWONLY')
    check('NEWONLY for an account from today -> VOUCHER_REDEEM_ERROR', find(pk, 213) is not None and find(pk, 212) is None, summary(pk))
    check('NEWONLY not deleted after refusal', q("SELECT COUNT(*) FROM vouchers WHERE voucher_code='NEWONLY'") == '1')
    sql(db, "UPDATE users SET created_at = NOW() - INTERVAL 2 DAY WHERE id = %d" % uid)
    pk = redeem('NEWONLY')
    check('NEWONLY for an older account -> OK + credits', find(pk, 212) is not None and find(pk, 6) is not None, summary(pk))
    pk = redeem('MULTI')
    check('MULTI (items only) -> OK, no credit update', find(pk, 212) is not None and find(pk, 6) is None, summary(pk))
    pk = redeem('MULTI')
    check('MULTI second time by the same user -> ERROR', find(pk, 213) is not None, summary(pk))
    check('expired voucher -> ERROR', find(redeem('OLD'), 213) is not None)
    check('unknown voucher -> ERROR', find(redeem('NOPE'), 213) is not None)
    c.close()
    time.sleep(0.5)
    check('single-use vouchers deleted, MULTI kept', q("SELECT GROUP_CONCAT(voucher_code ORDER BY voucher_code) FROM vouchers") == 'MULTI,OLD',
          q("SELECT GROUP_CONCAT(voucher_code) FROM vouchers"))
    check('credits 115', q("SELECT credits FROM users WHERE id=%d" % uid) == '115', q("SELECT credits FROM users WHERE id=%d" % uid))
    check('vouchers_history has 3 rows', q("SELECT COUNT(*) FROM vouchers_history WHERE user_id=%d" % uid) == '3',
          q("SELECT * FROM vouchers_history"))
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
