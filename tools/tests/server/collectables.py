#!/usr/bin/env python3
"""Collectables: store page shows only the active item, GameScheduler rotates after the lifetime, typo/unknown sprite
-> normal page, the active item is buyable for rank 1, :reload collectables, rows for missing pages rotate safely."""
import os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

db = DB_PREFIX + 'collectables'
create_db(db)
uid = create_user(db, 'buyer', 'tB', rank=1, credits=100)
aid = create_user(db, 'admin', 'tA', rank=7, credits=100)
room = create_flat(db, aid, 'flat')
sql(db, "INSERT INTO catalogue_collectables VALUES (9, 28, 0, 3, 0, 'rare_dragonlamp*4,rare_dragonlamp*0'),"
        "(12, 28, 0, 3600, 0, 'typo_sprite'), (13, 28, 9999999999, 3600, 7, 'rare_dragonlamp*2, rare_dragonlamp*8'),"
        "(9001, 9002, 0, 3600, 1, 'a,b,c'), (9003, 9004, 1, 3600, 1, 'a,b,c')")
q = lambda s: sql(db, s).strip()

def page(c, name):
    c.send(102, b'production/' + name.encode() + b'/en')
    b = c.wait_for(127, 5) or b''
    return [l.split(b'\t')[8].decode() for l in b.split(b'\r') if l.startswith(b'p:')]

with Server(db) as srv:
    c = V14Client().connect(port=srv.port); c.login_sso('tB'); c.recv_all()
    time.sleep(2)
    a1 = page(c, 'Area')
    check('Area shows one active collectable', len(a1) == 1 and a1[0] in ('rare_dragonlamp*4', 'rare_dragonlamp*0'), a1)
    time.sleep(4.5)
    a2 = page(c, 'Area')
    check('Area rotated after the lifetime', len(a2) == 1 and a2 != a1, (a1, a2))
    candy = page(c, 'Candy')
    check('typo sprite -> normal Candy page', len(candy) > 1, len(candy))
    asian = page(c, 'Asian')
    check('Asian shows current_position 7 mod 2 -> rare_dragonlamp*8', asian == ['rare_dragonlamp*8'], asian)
    check('rows for missing pages rotated (expiry in the future)',
          q("SELECT GROUP_CONCAT(expiry > UNIX_TIMESTAMP() ORDER BY store_page) FROM catalogue_collectables WHERE store_page > 9000") == '1,1',
          q("SELECT store_page, current_position, expiry FROM catalogue_collectables"))
    # rank 1 buys the active collectable (admin page needs a higher rank)
    c.send(100, ('\r\r\r%s\r\r0' % (a2[0] if a2 else '')).encode('latin-1'))
    time.sleep(1.5); c.recv_all()
    check('rank 1 bought the active collectable', q("SELECT credits FROM users WHERE id=%d" % uid) != '100' and
          q("SELECT COUNT(*) FROM items WHERE user_id=%d" % uid) == '1',
          (q("SELECT credits FROM users WHERE id=%d" % uid), q("SELECT COUNT(*) FROM items WHERE user_id=%d" % uid)))
    a = V14Client().connect(port=srv.port); a.login_sso('tA'); a.recv_all(); a.enter_flat(room); a.recv_all()
    sql(db, "DELETE FROM catalogue_collectables")
    al = find(a.chat(':reload collectables'), 139) or a.wait_for(139, 3)
    check(':reload collectables alert', al is not None, al)
    check('empty table after reload -> normal Area page', len(page(c, 'Area')) > 1)
    c.close(); a.close()
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
