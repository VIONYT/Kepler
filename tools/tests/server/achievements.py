#!/usr/bin/env python3
"""Achievements: login streak, registration duration, happy hour, motto, looks, graduate (tutorial), room entry,
same-day relogin does not count, selected badge follows the level; login streak by users.last_login (a session across
midnight still counts the next day, a gap resets it, logout does not change last_login); empty achievements table
does not break anything."""
import os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

db = DB_PREFIX + 'achievements'
create_db(db)
now = int(time.time())
uid = create_user(db, 'alice', 'tA', last_online=now - 86400, last_login=now - 86400)
sql(db, "UPDATE users SET created_at = NOW() - INTERVAL 30 DAY WHERE id=%d" % uid)
sql(db, "INSERT INTO users_achievements VALUES (10, %d, 4)" % uid)  # ACH_Login1 at 4/5, logged in yesterday
for r in range(9001, 9005):
    sql(db, "INSERT INTO room_visits (room_id, user_id) VALUES (%d, %d)" % (r, uid))
for k in ('weekday', 'weekend'):
    sql(db, "INSERT INTO settings VALUES ('happy.hour.%s.start','00:00:00'),('happy.hour.%s.end','23:59:59')" % (k, k))
flat = create_flat(db, uid, 'ach flat')
# carol logged in yesterday and stayed online past midnight (logout today): today still counts
carol = create_user(db, 'carol', 'tC', last_login=now - 86400, last_online=now - 60)
sql(db, "INSERT INTO users_achievements VALUES (10, %d, 2)" % carol)
# dave last logged in two days ago and logged out yesterday: the streak is broken
dave = create_user(db, 'dave', 'tD', last_login=now - 2 * 86400, last_online=now - 86400)
sql(db, "INSERT INTO users_achievements VALUES (10, %d, 2)" % dave)
progress = lambda u: sql(db, "SELECT achievement_id, progress FROM users_achievements WHERE user_id=%d ORDER BY achievement_id" % u)

with Server(db) as srv:
    c = V14Client().connect(port=srv.port); c.login_sso('tA'); c.recv_all()
    c.send(7); check('GET_INFO -> USER_OBJECT', find(c.recv_all(), 5) is not None)
    c.send(44, b64(6) + string('a new motto') + b64(4) + string('1000118001270012900121002'))  # UPDATE motto + figure
    c.recv_all()
    c.send(44, b64(6) + string('a new motto'))  # same motto again: no change
    c.recv_all()
    c.send(249, vl64(0))  # tutorial finished
    c.recv_all()
    c.enter_flat(flat); c.recv_all()
    c.send(158, body(0, 'ACH_RegistrationDuration2', True)); c.recv_all()
    c.close()
    time.sleep(1)
    got = sorted(sql(db, "SELECT badge FROM users_badges WHERE user_id=%d" % uid).split())
    expect = sorted(['ACH_Login1', 'ACH_RegistrationDuration2', 'ACH_HappyHour1', 'ACH_Motto1', 'ACH_AvatarLooks1',
                     'ACH_Graduate1', 'ACH_RoomEntry1'])
    check('achievement badges', got == expect, got)
    check('selected badge ACH_RegistrationDuration2', 'ACH_RegistrationDuration2' in sql(db, "SELECT badge FROM users WHERE id=%d" % uid))
    ach1 = progress(uid)
    # second login the same day: the streak must not change
    create_user(db, 'alice', 'tA2')
    c = V14Client().connect(port=srv.port); c.login_sso('tA2'); c.recv_all(); c.close(); time.sleep(1)
    ach2 = progress(uid)
    check('same-day relogin: level 2 continues at 5, no +1', ach2 == ach1.replace('10\t5\n', '10\t5\n11\t5\n'), (ach1, ach2))
    for name, ticket in (('carol', 'tC'), ('dave', 'tD')):
        c = V14Client().connect(port=srv.port); c.login_sso(ticket); c.recv_all(); c.close()
    time.sleep(1)
    check('session across midnight: streak continues (2 -> 3)', '10\t3' in progress(carol).splitlines(), progress(carol))
    check('gap of a day: streak reset to 1', '10\t1' in progress(dave).splitlines(), progress(dave))
    last_login, last_online = map(int, sql(db, "SELECT last_login, last_online FROM users WHERE id=%d" % carol).split())
    check('login writes last_login, logout only last_online', now <= last_login <= last_online, (now, last_login, last_online))
    check('error.log empty', srv.error_log() == '', srv.error_log())

# empty achievements table
sql(db, "DELETE FROM achievements")
bob = create_user(db, 'bob', 'tB')
bflat = create_flat(db, bob, 'f')
with Server(db) as srv:
    c = V14Client().connect(port=srv.port); c.login_sso('tB')
    c.send(7); check('empty table: GET_INFO -> USER_OBJECT', find(c.recv_all(), 5) is not None)
    c.send(44, b64(6) + string('m2')); c.recv_all()
    c.enter_flat(bflat); c.recv_all(); c.close()
    time.sleep(0.5)
    check('empty table: no progress rows for bob', progress(bob) == '', progress(bob))
    check('empty table: error.log empty', srv.error_log() == '', srv.error_log())
done()
