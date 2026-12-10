#!/usr/bin/env python3
"""Kepler-Web housekeeping (staff pages) e2e: access control on every route, CSRF, news, users/credits/rank, bans
(web + game), room ads/badges (RCON), transactions, settings, audit log."""
import html, os, re, socket, struct, sys, threading, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_staff'
HK = '/allseeingeye/hk'
fails = []


def check(name, cond, info=''):
    print('%-66s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else str(info)[:600]))
    if not cond:
        fails.append(name)


def q1(query):
    return sql(DB, query).strip()


def csrf(text):
    m = re.search(r'name="csrf" value="([0-9a-f]{64})"', text)
    return m.group(1) if m else None


GET_ROUTES = ['', '/articles', '/articles/create', '/articles/edit?id=1', '/users/search?query=a', '/users/edit?id=1',
              '/bans', '/room_ads', '/room_badges', '/transaction/lookup?query=1', '/transaction/track_item?id=1',
              '/configurations']
POST_ROUTES = ['/logout', '/articles/create', '/articles/edit', '/articles/delete', '/articles/preview', '/users/edit',
               '/bans/ban', '/bans/unban', '/room_ads/create', '/room_ads/save', '/room_ads/delete',
               '/room_badges/create', '/room_badges/delete', '/configurations']

create_db(DB)
admin = create_web_user(DB, 'admin', 'secret123', rank=7)
admin2 = create_web_user(DB, 'admin2', 'secret123', rank=7)
mod = create_web_user(DB, 'moddy', 'secret123', rank=6)
normal = create_web_user(DB, 'normalo', 'secret123', rank=1, credits=100, motto='<script>alert(1)</script>')
victim = create_web_user(DB, 'victim', 'secret123', rank=1)
mod2 = create_web_user(DB, 'moddy2', 'secret123', rank=6)
ipuser = create_web_user(DB, 'ipuser', 'secret123', rank=1)
online = create_web_user(DB, 'onliner', 'secret123', ticket='tOn1', rank=1, credits=40)
flat = create_flat(DB, admin, name='Ad flat')
sql(DB, "DELETE FROM housekeeping_audit_log")

try:
    with Server(DB) as game, WebServer(DB, rcon_port=game.rcon_port, extra_env={'TRUSTED_PROXIES': '127.0.0.1'}) as web:
        g = WebClient(web.port)

        # --- guests
        r = g.get(HK)
        check('guest: HK root shows login form', r.status == 200 and 'name="hkpassword"' in r.text and 'Active bans' not in r.text, r)
        bad = [p for p in GET_ROUTES[1:] if not (lambda x: x.status == 302 and x.location.endswith(HK))(g.get(HK + p))]
        check('guest: every HK GET route redirects to the login', not bad, bad)
        bad = [p for p in POST_ROUTES if g.post_form(HK + p, {'id': '1'}).status != 403]
        check('guest: every HK POST route is 403', not bad, bad)

        # --- normal user logged into the site
        n = WebClient(web.port)
        n.post_form('/account/submit', {'username': 'normalo', 'password': 'secret123'})
        check('normal user is logged into the site', n.get('/me').status == 200)
        check('normal user: no Housekeeping tab', 'Housekeeping</a>' not in n.get('/me').text)
        bad = [p for p in GET_ROUTES[1:] if not (lambda x: x.status == 302 and x.location.endswith(HK))(n.get(HK + p))]
        check('normal user: every HK GET route redirects to the login', not bad, bad)
        bad = [p for p in POST_ROUTES if n.post_form(HK + p, {'id': '1', 'csrf': 'x'}).status != 403]
        check('normal user: every HK POST route is 403', not bad, bad)
        r = n.post_form(HK + '/login', {'hkusername': 'normalo', 'hkpassword': 'secret123'})
        check('normal user: HK login refused', r.status == 302 and 'permission' in n.get(HK).text, r)
        check('normal user: still no dashboard after HK login', 'Active bans' not in n.get(HK).text and n.get(HK + '/bans').status == 302)
        r = n.post_form(HK + '/login', {'hkusername': 'admin', 'hkpassword': 'wrong'})
        check('HK login with wrong password refused', 'Incorrect username or password' in html.unescape(n.get(HK).text))

        # --- admin
        a = WebClient(web.port)
        a.post_form('/account/submit', {'username': 'admin', 'password': 'secret123'})
        check('admin: Housekeeping tab on the site', 'allseeingeye/hk">Housekeeping</a>' in a.get('/me').text)
        check('admin with site login only: HK asks for the password', 'name="hkpassword"' in a.get(HK).text and a.get(HK + '/bans').status == 302)
        old_sid = a.cookie('HTTPSESSID')
        r = a.post_form(HK + '/login', {'hkusername': 'admin', 'hkpassword': 'secret123'})
        check('admin: HK login redirects to the dashboard', r.status == 302 and r.location.endswith(HK), r)
        check('HK login rotates the session id', a.cookie('HTTPSESSID') != old_sid)
        r = a.get(HK)
        t = r.text
        token = csrf(t)
        check('admin: dashboard 200 with stats and players', r.status == 200 and 'Active bans' in t and 'normalo' in t, t[-2000:])
        check('dashboard: CSRF token in the page', token is not None)
        check('dashboard: motto escaped', '<script>alert(1)</script>' not in t and '&lt;script&gt;alert(1)&lt;/script&gt;' in t)
        check('dashboard: no external scripts', 'code.jquery.com' not in t and 'github.io' not in t)
        bad = [p for p in GET_ROUTES if a.get(HK + p).status not in (200, 302)]
        check('admin: every HK GET route answers', not bad, bad)
        bad = [p for p in GET_ROUTES if 'Error' in a.get(HK + p).text[:300]]
        check('admin: no error pages', not bad, bad)

        # CSRF
        check('POST without CSRF token is 403', a.post_form(HK + '/users/edit', {'id': normal, 'action': 'credits', 'amount': 5}).status == 403)
        check('POST with a wrong CSRF token is 403', a.post_form(HK + '/users/edit', {'id': normal, 'action': 'credits', 'amount': 5, 'csrf': '0' * 64}).status == 403)
        check('no credits given without a valid token', q1("SELECT credits FROM users WHERE id=%d" % normal) == '100')
        check('GET on a POST action changes nothing', a.get(HK + '/bans/ban?username=victim&hours=5&reason=x').status == 302 and q1("SELECT COUNT(*) FROM users_bans") == '0')

        # --- news
        r = a.post_form(HK + '/articles/create', [('csrf', token), ('title', 'HK <b>news</b>'), ('shortstory', 'short & sweet'),
                                                  ('fullstory', '[b]bold[/b] <script>alert(2)</script>'), ('categories', '2'),
                                                  ('categories', '7'), ('categories', '999'), ('published', 'true'), ('datePublished', '')])
        check('create article redirects to the list', r.status == 302 and r.location.endswith(HK + '/articles'), r)
        aid = int(q1("SELECT id FROM site_articles WHERE title='HK <b>news</b>'") or 0)
        check('article row written (author = admin)', aid > 0 and q1("SELECT author_id FROM site_articles WHERE id=%d" % aid) == str(admin))
        check('categories saved (unknown id ignored)', q1("SELECT GROUP_CONCAT(category_id ORDER BY category_id) FROM site_articles_categories WHERE article_id=%d" % aid) == '2,7')
        t = WebClient(web.port).get('/articles').text
        check('new article shows on /articles for guests', 'HK &lt;b&gt;news&lt;/b&gt;' in t and '<b>bold</b>' in t and '<script>alert(2)' not in t, t[-1500:])
        check('HK article list shows it', 'HK &lt;b&gt;news&lt;/b&gt;' in a.get(HK + '/articles').text)
        r = a.post_form(HK + '/articles/create', {'csrf': token, 'title': '', 'fullstory': 'kept text'})
        check('create with empty title: error, form keeps text', r.status == 200 and 'The title must be' in r.text and 'kept text' in r.text, r.text[-800:])
        r = a.post_form(HK + '/articles/create', {'csrf': token, 'title': 'x', 'topstoryOverride': 'javascript:alert(1)'})
        check('create with javascript: image refused', 'Image URLs must start' in r.text and q1("SELECT COUNT(*) FROM site_articles WHERE title='x'") == '0')
        r = a.post_form(HK + '/articles/edit', {'csrf': token, 'id': aid, 'title': 'HK edited', 'fullstory': 'new', 'datePublished': '2026-01-02T03:04'})
        check('edit article (unpublish, date)', r.status == 302 and q1("SELECT CONCAT(title,'|',is_published,'|',created_at) FROM site_articles WHERE id=%d" % aid) == 'HK edited|0|2026-01-02 03:04:00')
        check('edit removed categories', q1("SELECT COUNT(*) FROM site_articles_categories WHERE article_id=%d" % aid) == '0')
        check('unpublished article gone for guests', 'HK edited' not in WebClient(web.port).get('/articles').text)
        r = a.post_form(HK + '/articles/preview', {'csrf': token, 'body': '[i]x[/i]<img src=x onerror=alert(1)>'})
        check('preview escapes + BBCode', r.status == 200 and '<i>x</i>' in r.text and '<img src=x' not in r.text, r.text)

        # --- moderator
        m = WebClient(web.port)
        m.post_form(HK + '/login', {'hkusername': 'moddy', 'hkpassword': 'secret123'})
        mt = m.get(HK).text
        mtoken = csrf(mt)
        check('moderator: dashboard', 'Active bans' in mt and mtoken and mtoken != token)
        check('moderator: no menu entries for admin pages', '/users/search' not in mt and '/configurations' not in mt and '/room_ads' not in mt)
        for p in ['/users/search', '/configurations', '/room_ads', '/users/edit?id=%d' % normal]:
            check('moderator: GET %s is 403' % p, m.get(HK + p).status == 403)
        check('moderator: POST credits is 403', m.post_form(HK + '/users/edit', {'csrf': mtoken, 'id': normal, 'action': 'credits', 'amount': 5}).status == 403)
        check('moderator: token of another session is 403', m.post_form(HK + '/bans/ban', {'csrf': token, 'username': 'victim', 'hours': 1, 'reason': 'x'}).status == 403)
        check('moderator: bans/transactions allowed', all(m.get(HK + p).status == 200 for p in ['/bans', '/transaction/lookup']))
        # review fix: room entry badges hand out badges for good (like :givebadge) -> admin only
        check('moderator: GET room badges is 403', m.get(HK + '/room_badges').status == 403)
        check('moderator: POST room badge is 403', m.post_form(HK + '/room_badges/create', {'csrf': mtoken, 'roomid': flat, 'badge': 'ADM'}).status == 403
              and q1("SELECT COUNT(*) FROM rooms_entry_badges") == '0')
        check('moderator: no menu entry for room badges', '/room_badges' not in mt)
        r = m.post_form(HK + '/articles/edit', {'csrf': mtoken, 'id': aid, 'title': 'hijack'})
        check("moderator cannot edit the admin's article", r.status == 302 and q1("SELECT title FROM site_articles WHERE id=%d" % aid) == 'HK edited')
        r = m.post_form(HK + '/articles/delete', {'csrf': mtoken, 'id': aid})
        check("moderator cannot delete the admin's article", q1("SELECT COUNT(*) FROM site_articles WHERE id=%d" % aid) == '1')
        m.post_form(HK + '/articles/create', {'csrf': mtoken, 'title': 'Mod news', 'published': 'true'})
        mid = int(q1("SELECT id FROM site_articles WHERE title='Mod news'") or 0)
        check('moderator creates own article', mid > 0)
        check("moderator's article has no edit button for others' articles", m.get(HK + '/articles').text.count('/articles/edit?id=') == 1)
        m.post_form(HK + '/articles/delete', {'csrf': mtoken, 'id': mid})
        check('moderator deletes own article', q1("SELECT COUNT(*) FROM site_articles WHERE id=%d" % mid) == '0')
        r = a.post_form(HK + '/articles/delete', {'csrf': token, 'id': aid})
        check('admin deletes any article', q1("SELECT COUNT(*) FROM site_articles WHERE id=%d" % aid) == '0')

        # --- bans
        v = WebClient(web.port)
        v.post_form('/account/submit', {'username': 'victim', 'password': 'secret123'})
        check('victim logged into the site', v.get('/me').status == 200)
        r = m.post_form(HK + '/bans/ban', {'csrf': mtoken, 'username': 'admin', 'hours': 5, 'reason': 'x'})
        check('moderator cannot ban an admin', q1("SELECT COUNT(*) FROM users_bans") == '0' and 'equal or higher rank' in html.unescape(m.get(HK + '/bans').text))
        r = m.post_form(HK + '/bans/ban', {'csrf': mtoken, 'username': 'victim', 'hours': 0, 'reason': 'x'})
        check('ban with 0 hours refused', q1("SELECT COUNT(*) FROM users_bans") == '0')
        r = m.post_form(HK + '/bans/ban', {'csrf': mtoken, 'username': 'victim', 'hours': 24, 'reason': 'Scamming <b>'})
        check('moderator bans victim', r.status == 302 and q1("SELECT CONCAT(ban_type,'|',message) FROM users_bans WHERE banned_value='%d'" % victim) == 'USER_ID|Scamming <b>')
        until = int(q1("SELECT banned_until FROM users_bans WHERE banned_value='%d'" % victim))
        check('ban length 24 h (unix time)', abs(until - (time.time() + 86400)) < 120, until)
        bt = m.get(HK + '/bans').text
        check('ban list shows the ban escaped', 'victim' in bt and 'Scamming &lt;b&gt;' in bt)
        check('victim: existing web session shows the ban page', 'banned' in v.get('/me', follow=True).text.lower())
        vv = WebClient(web.port)
        r = vv.post_form('/account/submit', {'username': 'victim', 'password': 'secret123'})
        check('victim: web login shows the ban page', r.status == 200 and 'Scamming' in html.unescape(r.text) and vv.get('/me').status == 302, r)
        create_user(DB, 'victim', 'tVic1')
        c = V14Client().connect(port=game.port)
        try:
            c.login_sso('tVic1')
            banned_msg = 'logged in'
        except RuntimeError as e:  # no LOGIN (3)
            banned_msg = str(e)
        check('victim: game login gets USER_BANNED, no LOGIN', 'USER_BANNED' in banned_msg, banned_msg)
        c.close()
        # online user gets banned while in the hotel
        o = V14Client().connect(port=game.port)
        o.login_sso('tOn1')
        o.recv_all(1.0)
        m.post_form(HK + '/bans/ban', {'csrf': mtoken, 'username': 'onliner', 'hours': 2, 'reason': 'bye'})
        b = o.wait_for(35, timeout=5)
        check('online user: USER_BANNED via RCON disconnect_user', b is not None and b'bye' in b, b)
        time.sleep(1.5)
        try:
            o.sock.settimeout(2)
            gone = o.sock.recv(65536)
            while gone:
                gone = o.sock.recv(65536)
            check('online user: disconnected', True)
        except Exception as e:
            check('online user: disconnected', False, e)
        o.close()
        # unban + re-ban (users_bans has one row per value)
        r = m.post_form(HK + '/bans/unban', {'csrf': mtoken, 'type': 'USER_ID', 'value': str(online)})
        check('unban removes the row', q1("SELECT COUNT(*) FROM users_bans WHERE banned_value='%d'" % online) == '0')
        sql(DB, "UPDATE users_bans SET banned_until = UNIX_TIMESTAMP() - 10 WHERE banned_value='%d'" % victim)
        check('expired ban: victim can log in again', WebClient(web.port).post_form('/account/submit', {'username': 'victim', 'password': 'secret123'}).location == '/me')
        m.post_form(HK + '/bans/ban', {'csrf': mtoken, 'username': 'victim', 'hours': 3, 'reason': 'again'})
        check('re-ban over an expired row works', q1("SELECT message FROM users_bans WHERE banned_value='%d'" % victim) == 'again')
        m.post_form(HK + '/bans/unban', {'csrf': mtoken, 'type': 'USER_ID', 'value': str(victim)})

        # review fix: 'also ban IP' never hits staff of equal/higher rank (incl. the banning moderator) on that IP
        sql(DB, "INSERT INTO users_ip_logs (user_id, ip_address, created_at) VALUES (%d, '127.0.0.1', NOW() + INTERVAL 1 MINUTE)" % victim)
        m.post_form(HK + '/bans/ban', {'csrf': mtoken, 'username': 'victim', 'hours': 2, 'reason': 'ip', 'ip': 'true'})
        check('IP ban refused when staff use the IP (nothing banned)', q1("SELECT COUNT(*) FROM users_bans") == '0'
              and 'equal or higher rank' in html.unescape(m.get(HK + '/bans').text))
        check('moderator not locked out by own IP ban', m.get(HK + '/bans').status == 200)
        sql(DB, "INSERT INTO users_ip_logs (user_id, ip_address, created_at) VALUES (%d, '10.0.0.1', NOW() - INTERVAL 1 DAY), "
                "(%d, '10.0.0.2', NOW()), (%d, '10.9.8.7', NOW())" % (admin2, admin2, ipuser))  # admin2 used 10.0.0.1 before, not latest
        sql(DB, "INSERT INTO users_ip_logs (user_id, ip_address, created_at) VALUES (%d, '10.0.0.1', NOW())" % normal)
        m.post_form(HK + '/bans/ban', {'csrf': mtoken, 'username': 'normalo', 'hours': 2, 'reason': 'ip', 'ip': 'true'})
        check('IP ban works when only lower ranks use the IP as latest', q1("SELECT GROUP_CONCAT(ban_type ORDER BY ban_type) FROM users_bans") == 'IP_ADDRESS,USER_ID')
        sql(DB, "DELETE FROM users_bans")
        m.post_form(HK + '/bans/ban', {'csrf': mtoken, 'username': 'ipuser', 'hours': 2, 'reason': 'ip', 'ip': 'true'})
        check('IP ban of a user on a private IP', q1("SELECT COUNT(*) FROM users_bans WHERE banned_value IN ('10.9.8.7', '%d')" % ipuser) == '2')
        sql(DB, "DELETE FROM users_bans")

        # review fix: moderators cannot lift bans on equal/higher ranks or shorten existing bans
        a.post_form(HK + '/bans/ban', {'csrf': token, 'username': 'moddy2', 'hours': 50, 'reason': 'staff abuse'})
        check('admin bans a moderator', q1("SELECT COUNT(*) FROM users_bans WHERE banned_value='%d'" % mod2) == '1')
        m.post_form(HK + '/bans/unban', {'csrf': mtoken, 'type': 'USER_ID', 'value': str(mod2)})
        check('moderator cannot unban another moderator', q1("SELECT COUNT(*) FROM users_bans WHERE banned_value='%d'" % mod2) == '1'
              and 'equal or higher rank' in html.unescape(m.get(HK + '/bans').text))
        a.post_form(HK + '/bans/unban', {'csrf': token, 'type': 'USER_ID', 'value': str(mod2)})
        check('admin unbans the moderator', q1("SELECT COUNT(*) FROM users_bans WHERE banned_value='%d'" % mod2) == '0')
        a.post_form(HK + '/bans/ban', {'csrf': token, 'username': 'victim', 'hours': 1000, 'reason': 'long'})
        long_until = q1("SELECT banned_until FROM users_bans WHERE banned_value='%d'" % victim)
        m.post_form(HK + '/bans/ban', {'csrf': mtoken, 'username': 'victim', 'hours': 1, 'reason': 'short'})
        check("moderator cannot shorten an admin's ban", q1("SELECT CONCAT(banned_until,'|',message) FROM users_bans WHERE banned_value='%d'" % victim) == long_until + '|long'
              and 'already banned' in html.unescape(m.get(HK + '/bans').text))
        a.post_form(HK + '/bans/unban', {'csrf': token, 'type': 'USER_ID', 'value': str(victim)})
        check('ban table empty again', q1("SELECT COUNT(*) FROM users_bans") == '0')

        # review fix: login throttle per account and IP: an attacker cannot lock staff out
        evil = WebClient(web.port)
        for _ in range(6):
            evil.post_form(HK + '/login', {'hkusername': 'admin2', 'hkpassword': 'wrong'}, headers={'X-Real-IP': '6.6.6.6'})
        r = evil.post_form('/account/submit', {'username': 'admin2', 'password': 'secret123'}, headers={'X-Real-IP': '6.6.6.6'})
        check('throttle: attacker IP locked after 5 failures', r.location != '/me', r)
        a2 = WebClient(web.port)
        r = a2.post_form('/account/submit', {'username': 'admin2', 'password': 'secret123'}, headers={'X-Real-IP': '7.7.7.7'})
        check('throttle: admin from another IP can log into the site', r.location == '/me', r)
        a2.post_form(HK + '/login', {'hkusername': 'admin2', 'hkpassword': 'secret123'}, headers={'X-Real-IP': '7.7.7.7'})
        check('throttle: and into the housekeeping', 'Active bans' in a2.get(HK).text)

        # --- users, credits, rank
        st = a.get(HK + '/users/search?field=username&query=norm').text
        check('user search by name', '/users/edit?id=%d' % normal in st and '&lt;script&gt;' in st)
        check('user search by id', '/users/edit?id=%d' % victim in a.get(HK + '/users/search?field=id&query=%d' % victim).text)
        check('user search with LIKE wildcard does not list all', '/users/edit?id=%d' % admin not in a.get(HK + '/users/search?field=username&query=%25').text)
        create_user(DB, 'onliner', 'tOn2')
        o = V14Client().connect(port=game.port)
        o.login_sso('tOn2')
        o.recv_all(1.0)
        r = a.post_form(HK + '/users/edit', {'csrf': token, 'id': online, 'action': 'credits', 'amount': 250})
        bal = o.wait_for(6, timeout=5)
        check('give 250 credits: DB', q1("SELECT credits FROM users WHERE id=%d" % online) == '290')
        check('give credits: online client gets CREDIT_BALANCE 290 (RCON)', bal is not None and b'290.0' in bal, bal)
        # review fix: a motto edit reaches the online user (RCON refresh_looks), so the old one is not written back
        sql(DB, "UPDATE users SET motto='OFFENSIVE' WHERE id=%d" % online)
        o.recv_all(0.5)
        a.post_form(HK + '/users/edit', {'csrf': token, 'id': online, 'action': 'save', 'motto': 'clean', 'email': 'o@example.com', 'rank': 1})
        time.sleep(1)
        o.recv_all(0.5)
        o.send(7)
        uo = o.wait_for(5, timeout=5)
        check('motto edit: online user GET_INFO has the new motto', uo is not None and b'clean' in uo and b'OFFENSIVE' not in uo, uo)
        o.close()
        for _ in range(50):
            if q1("SELECT is_online FROM users WHERE id=%d" % online) == '0':
                break
            time.sleep(0.1)
        check('credits given while online survive the logout', q1("SELECT CONCAT(is_online,'|',credits) FROM users WHERE id=%d" % online) == '0|290')
        a.post_form(HK + '/users/edit', {'csrf': token, 'id': online, 'action': 'credits', 'amount': -1000})
        check('taking more credits than the balance is refused', q1("SELECT credits FROM users WHERE id=%d" % online) == '290')
        check('credit gift logged in users_transactions', q1("SELECT CONCAT(credit_cost,'|',description) FROM users_transactions WHERE user_id=%d" % online) == '250|Housekeeping credits')
        r = a.post_form(HK + '/users/edit', {'csrf': token, 'id': normal, 'action': 'save', 'motto': 'new motto', 'email': 'n@example.com', 'rank': 2})
        check('edit user: motto, email, rank', q1("SELECT CONCAT(motto,'|',email,'|',rank) FROM users WHERE id=%d" % normal) == 'new motto|n@example.com|2')
        a.post_form(HK + '/users/edit', {'csrf': token, 'id': normal, 'action': 'save', 'motto': 'x', 'email': 'n@example.com', 'rank': 7})
        check('cannot give a rank as high as your own', q1("SELECT CONCAT(motto,'|',rank) FROM users WHERE id=%d" % normal) == 'new motto|2')
        a.post_form(HK + '/users/edit', {'csrf': token, 'id': normal, 'action': 'save', 'motto': 'x', 'email': 'not-an-email', 'rank': 1})
        check('invalid email refused', q1("SELECT email FROM users WHERE id=%d" % normal) == 'n@example.com')
        a.post_form(HK + '/users/edit', {'csrf': token, 'id': admin2, 'action': 'credits', 'amount': 5})
        check('cannot edit a user with the same rank', q1("SELECT credits FROM users WHERE id=%d" % admin2) == '500'
              and 'equal or higher rank' in a.get(HK + '/users/edit?id=%d' % admin2).text)
        check('transactions lookup shows the credit gift', 'Housekeeping credits' in a.get(HK + '/transaction/lookup?query=onliner').text)
        check('transactions lookup by id + unknown user', 'Housekeeping credits' in a.get(HK + '/transaction/lookup?query=%d' % online).text
              and 'does not exist' in a.get(HK + '/transaction/lookup?query=nobody').text)

        # demoting the moderator ends their housekeeping access at once
        a.post_form(HK + '/users/edit', {'csrf': token, 'id': mod, 'action': 'save', 'motto': '', 'email': 'moddy@example.com', 'rank': 2})
        check('demoted moderator: HK GET redirects', m.get(HK + '/bans').status == 302)
        check('demoted moderator: HK POST 403', m.post_form(HK + '/bans/ban', {'csrf': mtoken, 'username': 'victim', 'hours': 1, 'reason': 'x'}).status == 403)

        # --- room ads
        a.post_form(HK + '/room_ads/create', {'csrf': token, 'roomid': flat, 'image': 'javascript:alert(1)', 'url': '', 'enabled': 'true'})
        check('room ad with a bad image URL refused', q1("SELECT COUNT(*) FROM rooms_ads") == '0')
        a.post_form(HK + '/room_ads/create', {'csrf': token, 'roomid': 999999, 'image': 'https://img.example/a.gif', 'enabled': 'true'})
        check('room ad for a missing room refused', q1("SELECT COUNT(*) FROM rooms_ads") == '0')
        a.post_form(HK + '/room_ads/create', {'csrf': token, 'roomid': flat, 'image': 'https://img.example/a.gif', 'url': 'https://example.com/', 'enabled': 'true'})
        ad = q1("SELECT id FROM rooms_ads")
        check('room ad created', ad != '')
        time.sleep(1)
        create_user(DB, 'admin', 'tAdm1')
        c = V14Client().connect(port=game.port)
        c.login_sso('tAdm1')
        c.enter_flat(flat)
        c.send(126)
        roomad = c.wait_for(208, timeout=5)
        check('game server shows the new ad (RCON refreshads)', roomad is not None and b'https://img.example/a.gif\thttps://example.com/' in roomad, roomad)
        c.close()
        a.post_form(HK + '/room_ads/save', {'csrf': token, 'id': ad, 'roomid': flat, 'image': 'https://img.example/b.gif', 'url': ''})
        check('room ad saved (disabled)', q1("SELECT CONCAT(image,'|',enabled) FROM rooms_ads") == 'https://img.example/b.gif|0')
        check('room ads page lists it', 'img.example/b.gif' in a.get(HK + '/room_ads').text)
        a.post_form(HK + '/room_ads/delete', {'csrf': token, 'id': ad})
        check('room ad deleted', q1("SELECT COUNT(*) FROM rooms_ads") == '0')

        # --- room badges
        a.post_form(HK + '/room_badges/create', {'csrf': token, 'roomid': flat, 'badge': 'X"><b>'})
        check('bad badge code refused', q1("SELECT COUNT(*) FROM rooms_entry_badges") == '0')
        a.post_form(HK + '/room_badges/create', {'csrf': token, 'roomid': flat, 'badge': 'VIP'})
        check('room badge created', q1("SELECT CONCAT(room_id,'|',badge) FROM rooms_entry_badges") == '%d|VIP' % flat)
        time.sleep(1)
        create_user(DB, 'victim', 'tVic2')
        c = V14Client().connect(port=game.port)
        c.login_sso('tVic2')
        c.enter_flat(flat)
        time.sleep(1)
        check('entering the room gives the badge (RCON refreshroombadges)', q1("SELECT COUNT(*) FROM users_badges WHERE user_id=%d AND badge='VIP'" % victim) == '1')
        c.close()
        a.post_form(HK + '/room_badges/delete', {'csrf': token, 'roomid': flat, 'badge': 'VIP'})
        check('room badge deleted', q1("SELECT COUNT(*) FROM rooms_entry_badges") == '0')

        # --- configuration
        a.post_form(HK + '/configurations', {'csrf': token, 'site.name': 'Kepl<er>'})
        check('setting saved', q1("SELECT value FROM settings WHERE setting='site.name'") == 'Kepl<er>')
        check('website uses the new setting at once (escaped)', 'Kepl&lt;er&gt;' in WebClient(web.port).get('/').text)
        # game settings reach the running game server at once (RCON reload_settings), a plain DB change does not
        welcome = lambda pk: [b for h, b in pk if h == 139 and b'HK welcome' in b]
        sql(DB, "UPDATE settings SET value='true' WHERE setting='welcome.message.enabled'")
        sql(DB, "UPDATE settings SET value='HK welcome DB %username%' WHERE setting='welcome.message.content'")
        create_user(DB, 'victim', 'tVic3')
        c = V14Client().connect(port=game.port)
        check('control: DB-only setting change is not used by the game server', not welcome(c.login_sso('tVic3')))
        c.close()
        a.post_form(HK + '/configurations', {'csrf': token, 'welcome.message.content': 'HK welcome %username%!'})
        time.sleep(1)
        create_user(DB, 'victim', 'tVic4')
        c = V14Client().connect(port=game.port)
        got = welcome(c.login_sso('tVic4'))
        check('game server uses the HK setting without :reload (welcome alert)', got and b'HK welcome victim!' in got[0], got)
        c.close()
        # race: logins while reloads run must never see a missing configuration
        stop = time.time() + 3
        payload = struct.pack('>i', 15) + b'reload_settings' + struct.pack('>i', 0)
        frame = struct.pack('>i', len(payload)) + payload

        def hammer():  # many reloads back to back on one connection (rcon() sleeps after each message)
            with socket.create_connection(('127.0.0.1', game.rcon_port), timeout=5) as conn:
                while time.time() < stop:
                    conn.sendall(frame * 20)
                    time.sleep(0.02)
        threads = [threading.Thread(target=hammer) for _ in range(4)]
        for t in threads:
            t.start()
        tries, ok = 0, 0
        while time.time() < stop:
            tries += 1
            create_user(DB, 'victim', 'tVic5')
            c = V14Client().connect(port=game.port)
            try:
                ok += bool(welcome(c.login_sso('tVic5')))
            except RuntimeError:
                pass
            c.close()
        for t in threads:
            t.join()
        check('logins during concurrent reloads all work', tries > 0 and ok == tries, (ok, tries))
        # reloads run one after another: a reload that read the DB earlier never swaps in its older snapshot last
        stop = time.time() + 60
        threads = [threading.Thread(target=hammer) for _ in range(3)]
        for t in threads:
            t.start()
        for i in range(10):
            sql(DB, "UPDATE settings SET value='HK welcome v%d %%username%%' WHERE setting='welcome.message.content'" % i)
            rcon(game.rcon_port, 'reload_settings')
        stop = 0
        for t in threads:
            t.join()
        time.sleep(1)
        create_user(DB, 'victim', 'tVic6')
        c = V14Client().connect(port=game.port)
        got = welcome(c.login_sso('tVic6'))
        check('concurrent reloads: game server ends with the last DB value', got and b'HK welcome v9 victim' in got[0], got)
        c.close()
        # a stale HK form (whole form posted) only writes the edited key, not values someone changed since rendering
        page = a.get(HK + '/configurations').text
        form = {html.unescape(k): html.unescape(v) for k, v in re.findall(r'<input type="(?:text|hidden)" name="([^"]+)"[^>]*value="([^"]*)"', page)}
        check('configurations form carries the rendered values', form.get('orig:site.name') == 'Kepl<er>', form.get('orig:site.name'))
        sql(DB, "UPDATE settings SET value='HK welcome newer %username%' WHERE setting='welcome.message.content'")
        form['site.name'] = 'Stale form'
        a.post_form(HK + '/configurations', form)
        check('stale form: edited key saved', q1("SELECT value FROM settings WHERE setting='site.name'") == 'Stale form')
        check('stale form: key changed since rendering keeps its new value',
              q1("SELECT value FROM settings WHERE setting='welcome.message.content'") == 'HK welcome newer %username%')
        time.sleep(1)
        create_user(DB, 'victim', 'tVic7')
        c = V14Client().connect(port=game.port)
        got = welcome(c.login_sso('tVic7'))
        check('stale form: game server keeps the newer value', got and b'HK welcome newer victim' in got[0], got)
        c.close()
        sql(DB, "UPDATE settings SET value='false' WHERE setting='welcome.message.enabled'")
        n_settings = q1("SELECT COUNT(*) FROM settings")
        a.post_form(HK + '/configurations', {'csrf': token, 'new.key': 'x'})
        check('unknown setting keys are not inserted', q1("SELECT COUNT(*) FROM settings") == n_settings)

        # --- audit log
        log = sql(DB, "SELECT action, user_id, target_id, message FROM housekeeping_audit_log")
        check('audit: logins', log.count('Housekeeping login') == 3, log)
        check('audit: bans as ban_user', 'ban_user\t%d\t%d\tScamming <b>' % (mod, victim) in log, log)
        check('audit: news, credits, user edit, ads, badges, settings', all(s in log for s in (
            'Created news article', 'Deleted news article', 'Gave 250 credits', 'Edited user normalo', 'Created room ad',
            'Added room badge VIP', 'Changed settings', 'Removed ban')), log)

        # --- logout
        r = a.post_form(HK + '/logout', {'csrf': token})
        check('HK logout', r.status == 302 and a.get(HK + '/bans').status == 302)
        check('site login stays after HK logout', a.get('/me').status == 200)
        check('old token useless after logout', a.post_form(HK + '/configurations', {'csrf': token, 'site.name': 'x'}).status == 403)

        time.sleep(1)
        check('web error log empty', web.error_log() == '', web.error_log()[-2000:])
        check('web stdout has no ERROR', 'ERROR' not in web.log(), [l for l in web.log().splitlines() if 'ERROR' in l][:5])
        check('game error log empty', game.error_log() == '', game.error_log()[-2000:])
finally:
    sql(DB, "SELECT 1")
    drop_db(DB)

print('\n%d FAILED: %s' % (len(fails), fails) if fails else '\nALL OK')
sys.exit(1 if fails else 0)
