#!/usr/bin/env python3
"""Wordfilter: chat/shout/whisper filtered for receivers with wordfilter_enabled, :reload wordfilter, messenger live and
offline (stored unfiltered), global switch wordfilter.enabled."""
import os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

db = DB_PREFIX + 'wordfilter'
create_db(db)
a_id = create_user(db, 'alice', 'tA', rank=7)
b_id = create_user(db, 'bob', 'tB', wordfilter_enabled=0)
c_id = create_user(db, 'carol', 'tC')
room = create_flat(db, a_id, 'wf flat')

def texts(pk, hdr):
    return [readable(x) for h, x in pk if h == hdr]

with Server(db) as srv:
    a = V14Client().connect(port=srv.port); a.login_sso('tA')
    b = V14Client().connect(port=srv.port); b.login_sso('tB')
    a.enter_flat(room); b.enter_flat(room)
    a.recv_all(1.0); b.recv_all(1.0)

    ga, gb = texts(a.chat('you FUCKing shitty one'), 24), texts(b.recv_all(1.0), 24)
    check('chat filtered for alice (case-insensitive, inside words)', any('you bobbaing bobbaty one' in x for x in ga), ga)
    check('chat unfiltered for bob (wordfilter_enabled=0)', any('you FUCKing shitty one' in x for x in gb), gb)
    b.send(55, string('BITCH please'))  # SHOUT
    ga, gb = texts(a.recv_all(1.0), 26), texts(b.recv_all(1.0), 26)
    check('shout filtered for alice, not for bob', any('bobba please' in x for x in ga) and any('BITCH please' in x for x in gb), (ga, gb))
    b.send(56, string('alice you bastard'))  # WHISPER
    ga = texts(a.recv_all(1.0), 25)
    check('whisper filtered for alice', any('bobba' in x and 'bastard' not in x for x in ga), ga)

    sql(db, "INSERT INTO wordfilter (word) VALUES ('kepler')")
    alert = texts(a.chat(':reload wordfilter'), 139)
    check(':reload wordfilter alert', any('Wordfilter has been reloaded' in x for x in alert), alert)
    ga = texts(a.chat('kepler rocks'), 24)
    check('new word filtered after reload', any('bobba rocks' in x for x in ga), ga)

    b.send(33, body(1, a_id, 'shit happens'))
    ga = texts(a.recv_all(1.0), 134)
    check('messenger live to alice filtered', any('bobba happens' in x for x in ga), ga)
    a.send(33, body(2, b_id, c_id, 'shit happens'))
    gb = texts(b.recv_all(1.0), 134)
    check('messenger live to bob unfiltered', any('shit happens' in x for x in gb), gb)
    stored = sql(db, "SELECT body FROM messenger_messages WHERE receiver_id = %d" % c_id)
    check('offline message stored unfiltered', 'shit happens' in stored, stored)
    b.close(); time.sleep(1)  # max.connections.per.ip = 2
    c = V14Client().connect(port=srv.port); c.login_sso('tC')
    c.send(12); c.recv_all(1.0)
    c.send(191)
    gc = texts(c.recv_all(1.0), 134)
    check('offline message filtered for carol on GETMESSAGES', any('bobba happens' in x for x in gc), gc)

    sql(db, "UPDATE settings SET value = 'false' WHERE setting = 'wordfilter.enabled'")
    a.chat(':reload settings')
    ga = texts(a.chat('fuck off'), 24)
    check('wordfilter.enabled=false: unfiltered', any('fuck off' in x for x in ga), ga)
    a.close(); c.close()
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
