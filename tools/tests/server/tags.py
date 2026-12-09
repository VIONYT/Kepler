#!/usr/bin/env python3
"""Tags: GET_USER_TAGS (263) -> TAG_LIST (350) only for users in the same room, only user tags (room_id/group_id 0)."""
import os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "harness"))
from v14client import *

db = DB_PREFIX + 'tags'
create_db(db)
a = create_user(db, 'alice', 'tA'); b = create_user(db, 'bob', 'tB')
room = create_flat(db, a, 'tagroom')
sql(db, f"INSERT INTO users_tags (user_id, tag) VALUES ({b}, 'music'), ({b}, 'pixel'); INSERT INTO users_tags (user_id, tag, room_id) VALUES ({b}, 'roomtag', 5)")

with Server(db) as srv:
    ca = V14Client().connect(port=srv.port); ca.login_sso('tA')
    ca.send(263, body(b)); check('not in a room: ignored', find(ca.recv_all(), 350) is None)
    cb = V14Client().connect(port=srv.port); cb.login_sso('tB')
    ca.enter_flat(room); cb.enter_flat(room)
    ca.send(263, body(b)); bd = find(ca.recv_all(), 350)
    tags = None
    if bd is not None:
        r = Reader(bd); tags = (r.int(), sorted(r.string() for _ in range(r.int())))
    check('TAG_LIST of bob: music, pixel (no room tag)', tags == (b, ['music', 'pixel']), tags)
    ca.send(263, body(a)); bd = find(ca.recv_all(), 350)
    check('own empty TAG_LIST', bd is not None and (Reader(bd).int(), Reader(bd[len(vl64(a)):]).int()) == (a, 0), bd)
    ca.send(263, body(99999)); check('unknown user: no TAG_LIST', find(ca.recv_all(), 350) is None)
    ca.close(); cb.close()
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
