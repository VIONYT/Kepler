#!/usr/bin/env python3
"""Badge manager: rank badges, selection kept, room entry badges (+ RCON refreshroombadges), :givebadge/:removebadge
online and offline, rank/HC badges refused, SETBADGE, achievement level-up moves the selected badge."""
import os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

db = DB_PREFIX + 'badges'
create_db(db)
adm = create_user(db, 'admin', 'tAdm', rank=7)
ali = create_user(db, 'alice', 'tA', badge='OLD', badge_active=1)
bob = create_user(db, 'bob', 'tB')
dora = create_user(db, 'dora', 'tD', badge='ACH_Login1', badge_active=1, last_online=int(time.time()) - 86400)
sql(db, "INSERT INTO users_badges (user_id, badge) VALUES (%d,'OLD'),(%d,'ACH_Login1'),(%d,'HC1')" % (ali, dora, dora))
sql(db, "INSERT INTO users_achievements (achievement_id, user_id, progress) VALUES (11,%d,7)" % dora)
sql(db, "INSERT INTO rank_badges (`rank`, badge) VALUES (7,'ADM')")
sql(db, "INSERT INTO rooms_entry_badges (room_id, badge) VALUES (1,'PUB')")
sql(db, "REPLACE INTO settings (setting, value) VALUES ('max.connections.per.ip','10')")
rows = lambda uid: sorted(sql(db, "SELECT badge FROM users_badges WHERE user_id=%d" % uid).split())

def available(bd):
    r = Reader(bd); n = r.int(); codes = [r.string() for _ in range(n)]
    return codes, r.int(), r.bool()

with Server(db) as srv:
    a = V14Client().connect(port=srv.port); a.login_sso('tA')
    m = V14Client().connect(port=srv.port); m.login_sso('tAdm')
    m.send(157); pk = m.recv_all(1.0)
    check('rank badge ADM in admin AVAILABLE_BADGES', b'ADM' in (find(pk, 229) or b''))
    a.send(157); pk = a.recv_all(1.0)
    codes, slot, show = available(find(pk, 229) or b'\x40\x40\x40')
    check('alice existing selection kept', codes == ['OLD'] and show, (codes, slot, show))

    pk = a.enter_public_room(1)
    check('entry badge PUB pushed to alice on room entry', any(h == 229 and b'PUB' in x for h, x in pk))
    check('PUB stored in users_badges', rows(ali) == ['OLD', 'PUB'], rows(ali))
    a.enter_public_room(1)
    check('re-entry does not duplicate', rows(ali) == ['OLD', 'PUB'], rows(ali))

    pk = m.enter_public_room(1)
    uo = b''.join(x for h, x in pk if h == 28)
    check('USER_OBJECTS shows alice badge OLD', b'alice' in uo and b'OLD' in uo)

    m.chat(':givebadge alice GIV'); pa = a.recv_all(1.0); pm = m.recv_all(0.5)
    check('alice got AVAILABLE_BADGES with GIV', any(h == 229 and b'GIV' in x for h, x in pa))
    check('room got USER_BADGE GIV', any(h == 228 and b'GIV' in x for h, x in pa + pm))
    check('users.badge=GIV', sql(db, "SELECT badge, badge_active FROM users WHERE id=%d" % ali).split() == ['GIV', '1'])

    m.chat(':removebadge alice GIV'); pa = a.recv_all(1.0)
    check('alice AVAILABLE_BADGES without GIV', any(h == 229 and b'GIV' not in x for h, x in pa))
    check('room USER_BADGE cleared', any(h == 228 and b'GIV' not in x for h, x in pa))
    check('GIV row deleted', 'GIV' not in rows(ali))

    m.chat(':givebadge bob OFF')
    check('offline givebadge stored', rows(bob) == ['OFF'], rows(bob))
    m.chat(':removebadge bob OFF')
    check('offline removebadge deleted', rows(bob) == [])
    pk = m.chat(':givebadge alice ADM')
    check('rank badge refused', b'rank' in b''.join(x for h, x in pk))

    a.send(158, body(0, 'PUB', True)); pk = a.recv_all(1.0) + m.recv_all(0.5)
    check('SETBADGE PUB -> USER_BADGE', any(h == 228 and b'PUB' in x for h, x in pk))

    sql(db, "INSERT INTO rooms_entry_badges (room_id, badge) VALUES (1,'NEW')")
    rcon(srv.rcon_port, 'refreshroombadges'); pa = a.recv_all(1.0)
    check('RCON refreshroombadges gave NEW to alice in room', any(h == 229 and b'NEW' in x for h, x in pa))
    check('NEW stored for both', 'NEW' in rows(ali) and 'NEW' in rows(adm), (rows(ali), rows(adm)))

    # achievement level-up replaces the selected lower level badge
    d = V14Client().connect(port=srv.port); d.login_sso('tD'); d.recv_all(1.0)
    check('selection moved to ACH_Login2', sql(db, "SELECT badge, badge_active FROM users WHERE id=%d" % dora).split() == ['ACH_Login2', '1'],
          sql(db, "SELECT badge, badge_active FROM users WHERE id=%d" % dora))
    check('ACH_Login1 replaced by ACH_Login2', 'ACH_Login2' in rows(dora) and 'ACH_Login1' not in rows(dora), rows(dora))
    d.send(157)
    codes, slot, show = available(find(d.recv_all(1.0), 229) or b'\x40\x40\x40')
    check('AVAILABLE_BADGES selects ACH_Login2', slot < len(codes) and codes[slot] == 'ACH_Login2' and show, (codes, slot, show))
    pk = m.chat(':removebadge dora HC1'); txt = b''.join(x for h, x in pk + m.recv_all(0.5))
    check('HC1 removal refused', b'Habbo Club' in txt, txt[:200])
    check('HC1 row untouched', 'HC1' in rows(dora))
    for c in (a, m, d):
        c.close()
    time.sleep(0.5)
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
