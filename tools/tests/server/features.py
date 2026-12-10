#!/usr/bin/env python3
"""Cross-feature game server scenario: one hotel with every ported server feature at once (account alerts, catalogue,
collectables, recycler, navigator, messenger, vouchers, achievements, entry badges, room ads, groups, tags, wordfilter,
:givebadge/:removebadge, :reload, transactions, RCON refreshes, guides, game history, is_online, online_time)."""
import json, os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

db = DB_PREFIX + 'features'
create_db(db)
yesterday = int(time.time()) - 86400
a = create_user(db, 'alice', 'tA', rank=7, credits=100, last_login=yesterday)
b = create_user(db, 'bob', 'tB', credits=100, tutorial_finished=0)
g = create_user(db, 'gina', 'tG')
sql(db, "UPDATE users SET created_at = NOW() - INTERVAL 30 DAY WHERE id=%d" % a)
sql(db, "INSERT INTO users_achievements VALUES (10, %d, 4)" % a)
sql(db, "REPLACE INTO settings (setting, value) VALUES ('max.connections.per.ip','10'),('guides.group.id','5')")
flat = create_flat(db, a, 'alice flat'); bflat = create_flat(db, b, 'bob flat')
sql(db, "INSERT INTO groups_details (id, name, description, owner_id, room_id, badge) VALUES (1,'G1','d',%d,%d,'b0101Xs01'),(5,'Guides','',1,0,'b0202Xs02')" % (a, flat))
sql(db, "INSERT INTO groups_memberships (user_id, group_id) VALUES (%d,5)" % g)
sql(db, "UPDATE users SET favourite_group=1 WHERE id=%d" % a)
sql(db, "INSERT INTO messenger_friends (from_id,to_id) VALUES (%d,%d)" % (a, g))
sql(db, "INSERT INTO users_tags (user_id, tag) VALUES (%d,'music')" % b)
sql(db, "INSERT INTO rooms_entry_badges (room_id, badge) VALUES (1,'PUB')")
sql(db, "INSERT INTO rooms_ads (room_id,url,image,enabled,is_loading_ad) VALUES (1,'http://x/c','http://x/a.gif',1,0)")
sql(db, "INSERT INTO cms_alerts (user_id, alert_type, message) VALUES (%d,'PRESENT','gift-alert')" % a)
sql(db, "INSERT INTO vouchers (voucher_code, credits) VALUES ('CRED10', 10)")
sql(db, "INSERT INTO catalogue_collectables VALUES (13, 28, 9999999999, 3600, 1, 'rare_dragonlamp*2,rare_dragonlamp*8')")
team = json.dumps({"teamCount": 2, "players": [{"score": 4, "teamId": 0, "userId": a}]})
sql(db, "INSERT INTO games_played_history (game_name, game_creator, game_type, map_id, winning_team, winning_team_score, extra_data, team_data) VALUES ('Old',%d,'BATTLEBALL',5,0,4,'1','%s')" % (a, team))
q = lambda s: sql(db, s).strip()

with Server(db) as srv:
    A = V14Client().connect(port=srv.port); pk = A.login_sso('tA') + A.recv_all()
    check('account alert on login', any(h == 139 and b'gift-alert' in x for h, x in pk))
    A.send(7); pk = A.recv_all(); check('GET_INFO -> USER_OBJECT', find(pk, 5) is not None)
    A.send(8); pk = A.recv_all(); check('GET_CREDITS 100', readable(find(pk, 6) or b'').startswith('100'))
    A.send(222); x = A.wait_for(303); r = Reader(x or b'')
    on, _, _, _, n = (r.bool(), r.int(), r.int(), r.int(), r.int()) if x else (False, 0, 0, 0, 0)
    check('recycler enabled with 3 rewards (no duplicates)', on and n == 3, (on, n))
    A.send(101, b'/production/en'); pk = A.recv_all(); check('GCIX -> CATALOGUE_PAGES', find(pk, 126) is not None)
    A.send(102, b'production/Asian/en'); bd = A.wait_for(127, 5) or b''
    items = [l.split(b'\t')[8] for l in bd.split(b'\r') if l.startswith(b'p:')]
    check('collectable page shows active item', items == [b'rare_dragonlamp*8'], items)
    A.send(150, body(0, 4)); pk = A.recv_all(); check('NAVIGATE -> NAVNODEINFO', find(pk, 220) is not None)
    A.send(12); pk = A.recv_all(); m = find(pk, 12); check('MESSENGERINIT lists gina', m is not None and b'gina' in m)
    A.send(129, body('CRED10')); pk = A.recv_all(); check('voucher redeemed', find(pk, 212) is not None)
    A.send(157); pk = A.recv_all(); bd = find(pk, 229) or b''
    check('achievement badges in AVAILABLE_BADGES', b'ACH_Login1' in bd and b'ACH_RegistrationDuration' in bd, readable(bd)[:200])
    A.send(44, b64(6) + string('new motto')); A.recv_all()
    check('ACH_Motto1', 'ACH_Motto1' in q("SELECT GROUP_CONCAT(badge) FROM users_badges WHERE user_id=%d" % a))
    pk = A.enter_public_room(1)
    check('entry badge PUB', any(h == 229 and b'PUB' in x for h, x in pk))
    A.send(126); ad = find(A.recv_all(), 208); check('room ad', ad == b'http://x/a.gif\thttp://x/c', ad)
    pk = A.enter_flat(flat)
    check('group badge on enter', find(pk, 309) is not None and b'b0101Xs01' in find(pk, 309))
    A.send(231, body(1)); pk = A.recv_all(); check('GROUP_INFO', find(pk, 311) is not None)
    B = V14Client().connect(port=srv.port); B.login_sso('tB'); B.enter_flat(flat); A.recv_all()
    A.send(263, body(b)); pk = A.recv_all(); check('TAG_LIST', b'music' in (find(pk, 350) or b''))
    A.chat('fuck that'); pb = B.recv_all()
    check('wordfilter on bob side', any(h == 24 and b'bobba' in x for h, x in pb))
    A.chat(':givebadge bob GIV'); time.sleep(0.5)
    check(':givebadge', 'GIV' in q("SELECT GROUP_CONCAT(badge) FROM users_badges WHERE user_id=%d" % b))
    A.chat(':removebadge bob GIV'); time.sleep(0.5)
    check(':removebadge', 'GIV' not in q("SELECT IFNULL(GROUP_CONCAT(badge),'') FROM users_badges WHERE user_id=%d" % b))
    al = A.chat(':reload achievements') + A.recv_all(); check(':reload achievements', find(al, 139) is not None)
    A.send(100, b'x\rx\rx\rCF_20_moneybag\r\r0'); A.recv_all()
    check('transactions (voucher+purchase)', q("SELECT COUNT(*) FROM users_transactions WHERE user_id=%d" % a) == '2')
    rcon(srv.rcon_port, 'refreshads'); rcon(srv.rcon_port, 'refreshroombadges')
    rcon(srv.rcon_port, 'refreshgroupperms', userId=a); rcon(srv.rcon_port, 'refreshgroup', groupId=1)
    A.recv_all()
    # guides
    G = V14Client().connect(port=srv.port); G.login_sso('tG')
    B.enter_flat(bflat); B.recv_all()
    B.send(355); x = B.wait_for(356); check('tutors available', x is not None and Reader(x).bool())
    B.send(356); inv = G.wait_for(355); check('guide invited', inv is not None)
    G.send(357, body(str(b))); pk = G.recv_all(); check('guide sent to room', find(pk, 286) is not None)
    check('guided_by stored', q("SELECT guided_by FROM users_statistics WHERE user_id=%d" % b) == str(g))
    # games lobby history
    A.enter_public_room(66); A.recv_all(); A.send(159); pk = A.recv_all(); il = find(pk, 232)
    check('game history in INSTANCELIST', il is not None and b'Old' in il)
    check('is_online', q("SELECT SUM(is_online) FROM users") == '3')
    for c in (A, B, G):
        c.close()
    time.sleep(2)
    check('online_time saved', q("SELECT COUNT(*) FROM users_statistics WHERE online_time > 0") != '0')
    check('alert disabled', q("SELECT is_disabled FROM cms_alerts") == '1')
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
