#!/usr/bin/env python3
"""Account alerts (cms_alerts): active alerts shown once on login as one ALERT, disabled afterwards; NULL/blank messages
and NULL timestamps do not break it. (TUTOR_SCORE alerts: see guides.py)"""
import os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "harness"))
from v14client import *

db = DB_PREFIX + 'alerts'
create_db(db)
uid = create_user(db, 'alice', 'tA')
sql(db, f"INSERT INTO cms_alerts (user_id, alert_type, message) VALUES ({uid}, 'PRESENT', 'A new gift has arrived.'), "
        f"({uid}, 'HC_EXPIRED', 'Your club expired.'), ({uid}, 'CREDIT_DONATION', 'old'), ({uid}, 'PRESENT', 'nullts'), "
        f"({uid}, 'PRESENT', NULL), ({uid}, 'PRESENT', '   ')")
sql(db, "UPDATE cms_alerts SET is_disabled = 1 WHERE message = 'old'")
sql(db, "UPDATE cms_alerts SET created_at = NULL WHERE message = 'nullts'")

with Server(db) as srv:
    c = V14Client().connect(port=srv.port); pk = c.login_sso('tA') + c.recv_all()
    alerts = [readable(x) for h, x in pk if h == 139]
    check('one ALERT with all active messages, separated by <br><br>', len(alerts) == 1 and
          'A new gift has arrived.<br><br>Your club expired.<br><br>nullts' in alerts[0], alerts)
    check('disabled alert not shown, no "null"', alerts and 'old' not in alerts[0] and 'null<' not in alerts[0] and not alerts[0].endswith('null'), alerts)
    check('all alerts disabled after login', sql(db, "SELECT COUNT(*) FROM cms_alerts WHERE is_disabled = 0").strip() == '0')
    c.close()
    create_user(db, 'alice', 'tA2')
    c = V14Client().connect(port=srv.port); pk = c.login_sso('tA2') + c.recv_all()
    check('alerts not shown twice', not [x for h, x in pk if h == 139])
    c.close()
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
