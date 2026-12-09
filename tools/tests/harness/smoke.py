#!/usr/bin/env python3
"""Game server smoke test: fresh DB, server start, SSO login, GET_INFO/GET_CREDITS, public room, flat, chat,
empty error.log. usage: smoke.py [-v]   (-v prints every packet; needs a built dist, see tools/tests/README.md)"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from v14client import *

db = DB_PREFIX + 'smoke'
create_db(db)
uid = create_user(db, 'harness', 'ticket-harness')
flat = create_flat(db, uid, 'Harness flat')
with Server(db) as srv:
    c = V14Client('-v' in sys.argv).connect(port=srv.port)
    for name, fn, expect in [
            ('SSO login -> LOGIN 3', lambda: c.login_sso('ticket-harness'), 3),
            ('GET_INFO 7 -> USER_OBJECT 5', lambda: (c.send(7), c.recv_all())[1], 5),
            ('GET_CREDITS 8 -> CREDIT_BALANCE 6', lambda: (c.send(8), c.recv_all())[1], 6),
            ('public room 1 -> ROOM_READY 69', lambda: c.enter_public_room(1), 69),
            ('flat -> ROOM_READY 69', lambda: c.enter_flat(flat), 69),
            ('chat -> CHAT_MESSAGE 24', lambda: c.chat('hello from harness'), 24)]:
        pk = fn()
        check(name, find(pk, expect) is not None, summary(pk))
    c.close()
    time.sleep(1)
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
