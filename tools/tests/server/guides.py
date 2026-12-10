#!/usr/bin/env python3
"""Guides program (Welcoming Party): GET_TUTORS_AVAILABLE 355 / INVITE_TUTORS 356 / ACCEPT_TUTOR_INVITATION 357,
invitation exists/expired/rejected, late accept, guide sent to the room + friends, never guidable again (also after a
tutorial restart), completion after guide.completion.minutes online time since the guiding (no credit from older
online time, no double credit), TUTOR_SCORE account alert when the guide is offline."""
import os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

db = DB_PREFIX + 'guides'
q = lambda s: sql(db, s).strip()

def setup(group_owner=1):
    create_db(db)
    sql(db, "INSERT INTO groups_details (id, name, description, owner_id) VALUES (5, 'Guides', '', %d)" % group_owner)
    sql(db, "REPLACE INTO settings (setting, value) VALUES ('guides.group.id', '5'), ('max.connections.per.ip', '10'), "
            "('guide.search.timeout.minutes', '1')")

def login(srv, name, ticket):
    create_user(db, name, ticket)
    c = V14Client().connect(port=srv.port); c.login_sso(ticket)
    return c

def tutors_available(c):
    c.send(355); x = c.wait_for(356)
    return None if x is None else Reader(x).bool()

# ---- invite, accept, expiry, completion
setup()
g = create_user(db, 'guide', 'tG')
n = create_user(db, 'newbie', 'tN', tutorial_finished=0)
n2 = create_user(db, 'newbie2', 'tN2', tutorial_finished=0)
room, room2 = create_flat(db, n, 'newbie flat'), create_flat(db, n2, 'newbie2 flat')
sql(db, "INSERT INTO groups_memberships (user_id, group_id) VALUES (%d, 5)" % g)
with Server(db) as srv:
    G = login(srv, 'guide', 'tG')
    N = login(srv, 'newbie', 'tN')
    N.enter_flat(room)
    check('newbie in own room: tutors available', tutors_available(N) is True)
    N.send(356)
    inv = G.wait_for(355)
    r = Reader(inv or b'\x02\x02')
    check('guide gets INVITATION with newbie id + name', (r.string(), r.string()) == (str(n), 'newbie'), inv)
    N.send(356); check('second invite -> INVITATION_EXISTS', N.wait_for(358) is not None)
    G.send(357, body(str(n)))
    pk = G.recv_all(1.5)
    check('guide after accept: ROOM_FORWARD + friend', find(pk, 286) is not None and find(pk, 137) is not None, summary(pk))
    pk = N.recv_all(1.5)
    check('newbie gets the guide as friend', find(pk, 137) is not None, summary(pk))
    G.send(357, body(str(n))); pk = G.recv_all(1.5)
    check('accepting a consumed invitation -> FOLLOW_FAILED, no forward', find(pk, 359) is not None and find(pk, 286) is None, summary(pk))
    check('newbie not guidable any more', tutors_available(N) is False)
    check('friendship both ways', q("SELECT COUNT(*) FROM messenger_friends") == '2', q("SELECT * FROM messenger_friends"))
    check('guided_by stored', q("SELECT guided_by FROM users_statistics WHERE user_id=%d" % n) == str(g))
    N.close(); time.sleep(1)
    N2 = login(srv, 'newbie2', 'tN2'); N2.enter_flat(room2)
    N2.send(356); check('newbie2 invites', G.wait_for(355) is not None)
    G.send(358, body(str(n2)))  # guide rejects
    t = time.time()
    check('INVITATION_EXPIRED after the search timeout (1 min)', N2.wait_for(360, 75) is not None, time.time() - t)
    N2.close(); time.sleep(1)
    sql(db, "UPDATE users_statistics SET online_time = 7200 WHERE user_id = %d" % n)
    N = login(srv, 'newbie', 'tN3')
    al = G.wait_for(139, 5)
    check('online guide gets completion alert', al is not None and b'completed guiding' in al, al)
    check('players_guided = 1', q("SELECT players_guided FROM users_statistics WHERE user_id=%d" % g) == '1')
    G.close(); N.close()
    check('error.log empty', srv.error_log() == '', srv.error_log())

# ---- group owner is a guide too, late accept, old online time, tutorial restart, no double credit
setup()
g1 = create_user(db, 'guide1', 'g1')
sql(db, "UPDATE groups_details SET owner_id = %d WHERE id = 5" % g1)
g2 = create_user(db, 'guide2', 'g2')
n = create_user(db, 'newbie', 'n1', tutorial_finished=0)
room = create_flat(db, n, 'newbie flat')
sql(db, "INSERT INTO groups_memberships (user_id, group_id) VALUES (%d, 5)" % g2)
sql(db, "INSERT INTO users_statistics (user_id, online_time) VALUES (%d, 7200)" % n)  # old online time must not count
with Server(db) as srv:
    G1 = login(srv, 'guide1', 'g1'); G2 = login(srv, 'guide2', 'g2')
    N = login(srv, 'newbie', 'n1'); N.enter_flat(room)
    N.send(356)
    check('owner and member both invited', G1.wait_for(355) is not None and G2.wait_for(355) is not None)
    G1.send(357, body(str(n))); G1.recv_all(1.5)
    G2.send(357, body(str(n))); check('late accept -> FOLLOW_FAILED', G2.wait_for(359, 3) is not None)
    N.recv_all(1)
    check('tutorial left unchanged', q("SELECT tutorial_finished FROM users WHERE id=%d" % n) == '0')
    N.close(); time.sleep(1)
    N = login(srv, 'newbie', 'n2')
    check('no credit from online time before the guiding', G1.wait_for(139, 3) is None)
    N.enter_flat(room); N.send(249, body(1)); time.sleep(0.5)
    check('tutorial restart -> still not guidable', tutors_available(N) is False)
    N.close(); time.sleep(1)
    sql(db, "UPDATE users_statistics SET online_time = guided_at_online_time + 7200 WHERE user_id = %d" % n)
    N = login(srv, 'newbie', 'n3')
    al = G1.wait_for(139, 4)
    check('completion after online time since the guiding', al is not None and b'completed guiding' in al, al)
    N.close(); time.sleep(1)
    N = login(srv, 'newbie', 'n4')
    check('no double credit', G1.wait_for(139, 3) is None)
    G1.close(); G2.close(); N.close()
    check('error.log empty', srv.error_log() == '', srv.error_log())

# ---- guide offline at completion: TUTOR_SCORE account alert on the next login
setup()
newb = create_user(db, 'newbie', 'tN'); guide = create_user(db, 'guide', 'tG')
sql(db, f"INSERT INTO messenger_friends VALUES ({newb},{guide}),({guide},{newb})")
sql(db, f"INSERT INTO users_statistics (user_id, online_time, guided_by) VALUES ({newb}, 7200, {guide})")
with Server(db) as srv:
    N = login(srv, 'newbie', 'tN'); N.recv_all()
    check('TUTOR_SCORE alert stored for the offline guide', q("SELECT alert_type, is_disabled FROM cms_alerts WHERE user_id=%d" % guide) == 'TUTOR_SCORE\t0',
          q("SELECT * FROM cms_alerts"))
    G = V14Client().connect(port=srv.port); pk = G.login_sso('tG') + G.recv_all()
    alerts = [readable(x) for h, x in pk if h == 139]
    check('guide sees the alert on login', len(alerts) == 1 and 'completed guiding newbie' in alerts[0] and 'total of 1 players' in alerts[0], alerts)
    check('alert disabled after login', q("SELECT is_disabled FROM cms_alerts") == '1')
    N.close(); G.close()
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
