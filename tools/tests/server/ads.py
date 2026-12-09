#!/usr/bin/env python3
"""Room ads: GETROOMAD (126) -> ROOM_AD (208) from rooms_ads (enabled, not loading ad), RCON refreshads, :reload ads."""
import os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "harness"))
from v14client import *

db = DB_PREFIX + 'ads'
create_db(db)
uid = create_user(db, 'alice', 'tA', rank=7)
room = create_flat(db, uid, 'adflat')
sql(db, "INSERT INTO rooms_ads (room_id, url, image, enabled, is_loading_ad) VALUES "
        "(1, 'http://example.com/click', 'http://example.com/a.gif', 1, 0),"
        "(1, NULL, 'http://example.com/disabled.gif', 0, 0),"
        "(-1, NULL, 'http://example.com/loading.gif', 1, 1)")

def room_ad(c):
    c.send(126); return find(c.recv_all(), 208)

with Server(db) as srv:
    c = V14Client().connect(port=srv.port); c.login_sso('tA')
    c.enter_public_room(1); c.recv_all()
    ad = room_ad(c); check('public room 1: enabled ad with click URL', ad == b'http://example.com/a.gif\thttp://example.com/click', ad)
    c.enter_flat(room); c.recv_all()
    ad = room_ad(c); check('flat without ad: no ad', ad == b'H', ad)
    sql(db, "UPDATE rooms_ads SET url = NULL WHERE image = 'http://example.com/a.gif'")
    rcon(srv.rcon_port, 'refreshads')
    c.enter_public_room(1); c.recv_all()
    ad = room_ad(c); check('RCON refreshads: ad without click URL', ad == b'http://example.com/a.gif\t', ad)
    al = find(c.chat(':reload ads') + c.recv_all(), 139)
    check(':reload ads alert', al is not None and b'Room ads' in al, al)
    c.close()
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
