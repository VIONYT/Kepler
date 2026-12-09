#!/usr/bin/env python3
"""Cross-area e2e for Kepler-Web + game server: register -> SSO game login, staff news, minimail, home + store +
guestbook, group + forum, credits/favourite group in the game, recommendations, staff page access, ban (web + game),
crawl of every GET route as guest/user/staff without 5xx, empty error logs."""
import gzip, html, json, os, re, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_final'
HK = '/allseeingeye/hk'
fails = []


def check(name, cond, info=''):
    print('%-66s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else str(info)[:600]))
    if not cond:
        fails.append(name)


def q(s):
    return sql(DB, s).strip()


def n(s):
    return int(q(s).split('\n')[-1] or 0)


def captcha(web, w):
    r = w.get('/captcha.jpg?t=%d' % time.time())
    assert r.status == 200, r
    return json.loads(gzip.decompress(open(os.path.join(web.dir, 'tmp', w.cookie('HTTPSESSID')), 'rb').read()))['captcha-text']


def login(web, name, pw='secret123'):
    w = WebClient(web.port)
    r = w.post_form('/account/submit', {'username': name, 'password': pw})
    assert r.status == 302 and r.location.endswith('/me'), (name, r, r.text[:300])
    return w


def csrf(text):
    m = re.search(r'name="csrf" value="([0-9a-f]{64})"', text)
    return m.group(1) if m else None


def wait_offline(uid):
    for _ in range(100):
        if n("SELECT is_online FROM users WHERE id=%d" % uid) == 0:
            return True
        time.sleep(0.1)
    return False


def credits_of(pk):
    b = find(pk, 6)
    return None if b is None else b.decode('latin-1').split('\x02')[0]


def checksums():
    out = {}
    for t in q("SHOW TABLES").split('\n'):
        out[t] = q("CHECKSUM TABLE `%s`" % t).split('\t')[-1]
    return out


create_db(DB)
q("INSERT INTO settings (setting, value) VALUES ('max.connections.per.ip', '10') ON DUPLICATE KEY UPDATE value = '10'")
admin = create_web_user(DB, 'admin', 'secret123', rank=7)
bob = create_web_user(DB, 'bob', 'secret123', ticket='tBob1', credits=50)
admin_flat = create_flat(DB, admin, name='Staff <pick> room')

try:
    with Server(DB) as game, WebServer(DB, rcon_port=game.rcon_port) as web:
        g = WebClient(web.port)
        # ---------------- registration -> login -> client SSO -> game
        r = g.get('/register')
        check('guest GET /register 200', r.status == 200 and 'bean.avatarName' in r.text, r)
        code = captcha(web, g)
        f = {'bean.avatarName': 'newbie', 'password': 'secret123', 'retypedPassword': 'secret123', 'bean.day': '5',
             'bean.month': '3', 'bean.year': '1990', 'bean.email': 'newbie@example.com', 'bean.retypedEmail': 'newbie@example.com',
             'bean.gender': 'M', 'bean.termsOfServiceSelection': 'true', 'bean.captchaResponse': code}
        r = g.post_form('/register', f)
        newbie = n("SELECT IFNULL(MAX(id),0) FROM users WHERE username='newbie'")
        check('register newbie -> 302 /me, user row', r.status == 302 and r.location.endswith('/me') and newbie > 0, (r, r.text[:500]))
        check('register: Argon2 hash + birthday DD.MM.YYYY + sso NULL',
              q("SELECT password LIKE '$argon2%%', birthday, sso_ticket IS NULL FROM users WHERE id=%d" % newbie) == '1\t05.03.1990\t1',
              q("SELECT password, birthday, sso_ticket FROM users WHERE id=%d" % newbie))
        check('registered session sees /me', 'newbie' in g.get('/me').text)
        r = g.post_form('/account/logout', {})
        check('logout POST', g.get('/me').status == 302)
        nb = login(web, 'newbie')
        r = nb.get('/client')
        m = re.search(r'sso\.ticket=([0-9a-f-]{36})', r.text)
        check('/client 200 with SSO ticket', r.status == 200 and m is not None, r.text[:500])
        ticket = m.group(1) if m else ''
        check('ticket stored in users.sso_ticket', q("SELECT sso_ticket FROM users WHERE id=%d" % newbie) == ticket)
        c = V14Client().connect(port=game.port)
        try:
            c.login_sso(ticket)
            ok = True
        except Exception as e:
            ok = e
        check('v14 client logs in with the web SSO ticket', ok is True, ok)
        c.send(8)
        pk = c.recv_all(1.5)
        check('game credits = registration default', credits_of(pk) is not None, pk)
        start_credits = n("SELECT credits FROM users WHERE id=%d" % newbie)
        check('sso ticket reset after login', q("SELECT IFNULL(sso_ticket,'') FROM users WHERE id=%d" % newbie) == '')
        c.close()
        check('newbie offline again', wait_offline(newbie))

        # ---------------- staff: HK login + news
        a = login(web, 'admin')
        r = a.post_form(HK + '/login', {'hkusername': 'admin', 'hkpassword': 'secret123'})
        check('admin HK login', r.status == 302, r)
        token = csrf(a.get(HK).text)
        check('HK dashboard has CSRF token', token is not None)
        r = a.post_form(HK + '/articles/create', [('csrf', token), ('title', 'Final <news>'), ('shortstory', 'short'),
                                                  ('fullstory', '[b]Hello[/b] <script>x</script>'), ('categories', '2'),
                                                  ('published', 'true'), ('datePublished', '')])
        aid = n("SELECT IFNULL(MAX(id),0) FROM site_articles")
        check('staff creates news', r.status == 302 and aid > 0, r)
        r = g.get('/articles')
        check('guest: news list shows article (escaped)', r.status == 200 and 'Final &lt;news&gt;' in r.text and 'Final <news>' not in r.text, r)
        r = g.get('/articles/%d-final-news' % aid)
        check('guest: article page BBCode + escaped body', r.status == 200 and '<b>Hello</b>' in r.text and '<script>x' not in r.text, r)
        r = nb.get('/me')
        check('/me news box shows article', 'Final &lt;news&gt;' in r.text, re.findall(r'(?s)<div id="newspromo">.{0,1500}', r.text)[:1] or r.text[:3000])

        # ---------------- minimail newbie -> bob (friends)
        q("INSERT INTO messenger_friends (from_id, to_id) VALUES (%d, %d)" % (newbie, bob))
        b = login(web, 'bob')
        r = nb.post_form('/minimail/sendMessage', {'recipientIds': str(bob), 'subject': 'Hi <bob>', 'body': '[b]yo[/b]<img src=x>'})
        check('minimail send', n("SELECT COUNT(*) FROM cms_minimail") == 2, (r, r.text[:300]))
        bob_copy = n("SELECT id FROM cms_minimail WHERE target_id=%d" % bob)
        nb_copy = n("SELECT id FROM cms_minimail WHERE target_id=%d" % newbie)
        r = b.post_form('/minimail/loadMessages', {'label': 'inbox'})
        check('bob inbox lists message (escaped)', 'Hi &lt;bob&gt;' in r.text and 'Hi <bob>' not in r.text, r.text[:500])
        r = b.post_form('/minimail/loadMessage', {'messageId': bob_copy, 'label': 'inbox'})
        check('bob reads message (BBCode, escaped)', '<b>yo</b>' in r.text and '<img src=x>' not in r.text, r.text[:800])
        r = b.post_form('/minimail/loadMessage', {'messageId': nb_copy, 'label': 'sent'})
        check('IDOR: bob cannot read newbie\'s copy', 'yo' not in r.text, r.text[:300])
        b.post_form('/minimail/deleteMessage', {'messageId': nb_copy, 'label': 'sent'})
        check('IDOR: bob cannot trash newbie\'s copy', q("SELECT is_trash, is_deleted FROM cms_minimail WHERE id=%d" % nb_copy) == '0\t0',
              q("SELECT * FROM cms_minimail"))
        r = b.post_form('/minimail/sendMessage', {'recipientIds': str(admin), 'subject': 'x', 'body': 'y'})
        check('minimail to non-friend refused', n("SELECT COUNT(*) FROM cms_minimail") == 2, r.text[:200])

        # ---------------- home: edit, store purchase, guestbook
        r = nb.post_form('/myhabbo/startSession/%d' % newbie, {})
        check('newbie starts home editing', r.status == 302, r)
        before = n("SELECT credits FROM users WHERE id=%d" % newbie)
        r = nb.post_form('/myhabbo/store/purchase_stickers', {'selectedId': 2})
        after = n("SELECT credits FROM users WHERE id=%d" % newbie)
        sid = n("SELECT IFNULL(MAX(s.id),0) FROM cms_stickers s WHERE s.user_id=%d AND s.sticker_id=2" % newbie)
        check('sticker purchase deducts 1 credit', after == before - 1 and sid > 0, (before, after, r.text[:300]))
        check('purchase logged in users_transactions', n("SELECT COUNT(*) FROM users_transactions WHERE user_id=%d" % newbie) >= 1)
        r = nb.post_form('/myhabbo/sticker/place_sticker', {'selectedStickerId': sid, 'zindex': 5})
        check('place sticker', 's_trax_sfx' in r.text, r.text[:300])
        gb = n("SELECT s.id FROM cms_stickers s JOIN cms_stickers_catalogue c ON c.id=s.sticker_id WHERE s.user_id=%d AND c.data='guestbookwidget'" % newbie)
        r = nb.post_form('/myhabbo/widget/add', {'widgetId': gb, 'zindex': 9})
        check('place guestbook widget', 'widget-%d' % gb in r.text, r.text[:300])
        r = nb.post_form('/myhabbo/save', {'stickers': '%d:10,10,5' % sid, 'widgets': '%d:100,100,9' % gb, 'stickienotes': '', 'background': ''})
        check('save home', r.status in (200, 302), r)
        nb.post_form('/myhabbo/cancel/%d' % newbie, {})
        r = g.get('/home/newbie')
        check('guest views home with sticker + guestbook', r.status == 200 and 's_trax_sfx' in r.text and 'guestbook' in r.text.lower(), r)
        r = b.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': '<i>hey</i>[b]hi[/b]'})
        entry = n("SELECT IFNULL(MAX(id),0) FROM cms_guestbook_entries")
        check('bob posts guestbook (escaped)', entry > 0 and '&lt;i&gt;hey' in r.text and '<b>hi</b>' in r.text, r.text[:400])
        # IDOR: third user deletes bob's entry / newbie's widget
        q("UPDATE users SET credits=credits WHERE 1")
        mallory = create_web_user(DB, 'mallory', 'secret123')
        ml = login(web, 'mallory')
        ml.post_form('/myhabbo/guestbook/remove', {'widgetId': gb, 'entryId': entry})
        check('IDOR: mallory cannot delete bob\'s guestbook entry', n("SELECT COUNT(*) FROM cms_guestbook_entries WHERE id=%d" % entry) == 1)
        ml.post_form('/myhabbo/startSession/%d' % newbie, {})
        r = ml.post_form('/myhabbo/startSession/%d' % newbie, {})
        check('startSession/<other id> only edits own home', r.location is None or r.location.endswith('/home/%d/id' % mallory),
              q("SELECT * FROM homes_edit_sessions"))
        ml.post_form('/myhabbo/startSession/%d' % mallory, {})
        ml.post_form('/myhabbo/widget/delete', {'widgetId': gb})
        ml.post_form('/myhabbo/sticker/remove_sticker', {'stickerId': sid})
        check('IDOR: mallory cannot remove newbie\'s widget/sticker',
              q("SELECT GROUP_CONCAT(is_placed ORDER BY id) FROM cms_stickers WHERE id IN (%d,%d)" % (min(gb, sid), max(gb, sid))) == '1,1',
              q("SELECT id,user_id,is_placed FROM cms_stickers WHERE id IN (%d,%d)" % (gb, sid)))
        ml.post_form('/myhabbo/cancel/%d' % mallory, {})
        r = b.post_form('/myhabbo/guestbook/remove', {'widgetId': gb, 'entryId': entry})
        check('author bob deletes own guestbook entry', n("SELECT COUNT(*) FROM cms_guestbook_entries WHERE id=%d" % entry) == 0)

        # ---------------- group + forum
        r = nb.post_form('/grouppurchase/purchase_ajax', {'name': 'Newbie <crew>', 'description': 'About us'})
        gid = n("SELECT IFNULL(MAX(id),0) FROM groups_details")
        check('newbie buys group', gid > 0 and 'Newbie &lt;crew&gt;' in r.text and
              n("SELECT credits FROM users WHERE id=%d" % newbie) == after - 20, (r.text[:400], q("SELECT credits FROM users WHERE id=%d" % newbie)))
        q("UPDATE groups_details SET badge='b0503Xs09114s05013s05015' WHERE id=%d" % gid)
        r = g.get('/groups/%d/id' % gid)
        check('guest views group page', r.status == 200 and 'Newbie &lt;crew&gt;' in r.text, r)
        r = nb.post_form('/discussions/actions/savetopic', {'groupId': gid, 'topicName': 'First <topic>', 'message': '[b]open[/b]',
                                                            'captcha': captcha(web, nb)})
        tid = n("SELECT IFNULL(MAX(id),0) FROM cms_forum_threads")
        check('newbie starts thread', tid > 0 and ('/discussions/%d/id' % tid) in r.text, r.text[:300])
        r = b.post_form('/groups/actions/join', {'groupId': gid})
        r = b.post_form('/discussions/actions/savepost', {'groupId': gid, 'topicId': tid, 'message': 'bob <reply>', 'captcha': captcha(web, b)})
        check('bob replies', n("SELECT COUNT(*) FROM cms_forum_replies WHERE thread_id=%d" % tid) == 2 and 'bob &lt;reply&gt;' in r.text, r.text[:300])
        r = g.get('/groups/%d/id/discussions/%d/id' % (gid, tid), follow=True)
        check('guest reads thread with reply', r.status == 200 and 'bob &lt;reply&gt;' in r.text and '<b>open</b>' in r.text, r)

        # ---------------- game: credits after web purchase, favourite group badge
        nb_flat = create_flat(DB, newbie, name='Newbie flat')
        r = nb.get('/client')
        ticket = re.search(r'sso\.ticket=([0-9a-f-]{36})', r.text).group(1)
        c = V14Client().connect(port=game.port)
        c.login_sso(ticket)
        c.send(8)
        pk = c.recv_all(1.5)
        cr = n("SELECT credits FROM users WHERE id=%d" % newbie)
        check('game client sees credits after sticker+group purchase', credits_of(pk) is not None and float(credits_of(pk)) == cr == start_credits - 21,
              (credits_of(pk), cr, start_credits))
        r = nb.post_form('/myhabbo/store/purchase_stickers', {'selectedId': 2})
        check('web purchase refused while in hotel', n("SELECT credits FROM users WHERE id=%d" % newbie) == cr, r.text[:200])
        c.enter_flat(nb_flat)
        c.recv_all(1.0)
        r = nb.post_form('/groups/actions/select_favorite', {'groupId': gid})
        check('select favourite group', r.text == 'OK' and n("SELECT favourite_group FROM users WHERE id=%d" % newbie) == gid, r.text)
        pk = c.recv_all(2.0)
        b309 = [x for h, x in pk if h == 309]
        check('v14: GROUP_BADGES (309) shows the favourite group badge', any(b'b0503Xs09114s05013s05015' in x for x in b309),
              [(h, readable(x)) for h, x in pk])
        c.close()
        wait_offline(newbie)

        # ---------------- community + recommendations
        q("INSERT INTO cms_recommended (recommended_id, type, is_staff_pick) VALUES (%d, 'ROOM', 1), (%d, 'GROUP', 0)" % (admin_flat, gid))
        r = g.get('/community')
        check('community shows recommended room (escaped)', r.status == 200 and 'Staff &lt;pick&gt; room' in r.text and
              'Staff <pick>' not in r.text, r.text[-2000:])
        r = nb.get('/me')
        check('/me shows staff pick room + recommended group (escaped)', 'Staff &lt;pick&gt; room' in r.text and
              'Newbie &lt;crew&gt;' in r.text and 'Newbie <crew>' not in r.text)

        # ---------------- staff pages: normal user denied
        r = nb.get(HK)
        check('normal user: GET HK -> redirect or HK login form only', (r.status in (302, 403) or 'hkpassword' in r.text) and 'csrf' not in r.text, (r, r.text[:1500]))
        r = nb.post_form(HK + '/login', {'hkusername': 'newbie', 'hkpassword': 'secret123'})
        check('normal user: HK login refused', nb.get(HK + '/bans').status in (302, 403) and csrf(nb.get(HK).text) is None, r)
        for p in ['/articles/create', '/bans/ban', '/users/edit', '/configurations', '/room_ads/create']:
            st = nb.post_form(HK + p, {'csrf': token, 'title': 'x', 'username': 'bob', 'hours': 5, 'reason': 'x'}).status
            check('normal user: POST %s denied' % p, st == 403, st)
        check('normal user: nothing written', n("SELECT COUNT(*) FROM users_bans") == 0 and n("SELECT COUNT(*) FROM site_articles") == 1)

        # ---------------- ban bob: web + game
        q("UPDATE users SET sso_ticket='tBob2' WHERE id=%d" % bob)
        r = a.post_form(HK + '/bans/ban', {'csrf': token, 'username': 'bob', 'hours': 5, 'reason': 'Final <test>'})
        check('staff bans bob', n("SELECT COUNT(*) FROM users_bans") == 1, (r, r.text[:300]))
        r = b.get('/me', follow=True)
        check('banned bob: live session shows ban page', 'Final &lt;test&gt;' in r.text and 'newbie' not in r.text, r.text[:500])
        r = WebClient(web.port).post_form('/account/submit', {'username': 'bob', 'password': 'secret123'})
        check('banned bob: web login not to /me', not (r.status == 302 and (r.location or '').endswith('/me')), r)
        c = V14Client().connect(port=game.port)
        try:
            c.login_sso('tBob2')
            res = 'logged in'
        except Exception as e:
            res = str(e)
        c.close()
        check('banned bob: game login refused', res != 'logged in', res)

        # ---------------- crawl all GET routes as guest / user / staff
        paths = []
        src = open(REPO + '/Kepler-Web/src/main/java/org/alexdev/http/kepler/Routes.java').read()
        for line in src.split('\n'):
            if 'addRoute' not in line or 'addRoute("",' in line:
                continue
            for lit in re.findall(r'(hk \+ )?"(/[^"]*)"', line):
                paths.append((HK if lit[0] else '') + lit[1])
            if re.search(r'addRoute\(new String\[\] \{ hk,', line):
                paths.append(HK)
        subst = {
            '/home/*': ['/home/newbie', '/home/nobody'], '/home/*/id': ['/home/%d/id' % newbie],
            '/myhabbo/startSession/*': ['/myhabbo/startSession/%d' % newbie], '/myhabbo/cancel/*': ['/myhabbo/cancel/%d' % newbie],
            '/groups/*': ['/groups/%d/id' % gid, '/groups/%d/id/discussions' % gid, '/groups/%d/id/discussions/%d/id' % (gid, tid),
                          '/groups/%d/id/discussions/page/2' % gid, '/groups/9999/id'],
            '/groups/actions/startEditingSession/*': ['/groups/actions/startEditingSession/%d' % gid],
            '/articles/*': ['/articles/%d-x' % aid, '/articles/archive', '/articles/category/events', '/articles/in/archive', '/articles/999'],
            '/help/*': ['/help/1'], '/tag/*': ['/tag/foo', '/tag/search?tag=foo'],
        }
        urls = []
        for p in paths:
            urls += subst.get(p, [p] if '*' not in p else [])
        urls = list(dict.fromkeys(urls + ['/home/newbie?x=1', '/minimail/loadMessages?label=inbox', '/minimail/loadMessage?messageId=%d' % nb_copy,
                                          '/habblet/proxy?hid=h120', '/habblet/proxy?hid=h122', '/profile?tab=2', '/profile?tab=3',
                                          '/profile?tab=4', '/profile?tab=5', '/profile?tab=6', '/myhabbo/groups/groupinfo?groupId=%d' % gid,
                                          '/habblet/habbosearchcontent?searchString=bo', '/myhabbo/avatarlist/membersearchpaging?groupId=%d' % gid,
                                          '/habblet/personalhighscores?gameId=0', HK + '/users/edit?id=%d' % newbie,
                                          HK + '/articles/edit?id=%d' % aid, HK + '/users/search?query=bo',
                                          HK + '/transaction/lookup?query=newbie', HK + '/transaction/track_item?id=1']))
        check('crawl: route list parsed', len(urls) > 150, len(urls))
        # more news: the news box switches to the 3-topstory layout
        q("INSERT INTO site_articles (title, short_story, full_story, is_published) VALUES ('Second', 's', 'f', 1), ('Third', 's', 'f', 1)")
        check('with 3 articles /me and /community render', nb.get('/me').status == 200 and g.get('/community').status == 200)
        r = g.get('/community')
        check('community shows recommended room (3 articles)', 'Staff &lt;pick&gt; room' in r.text and 'Staff <pick>' not in r.text)
        t = nb.get('/me').text
        check('/me shows staff pick room + recommended group (3 articles)', 'Staff &lt;pick&gt; room' in t and 'Newbie &lt;crew&gt;' in t and 'Newbie <crew>' not in t)
        before = checksums()
        roles = [('guest', WebClient(web.port)), ('user', nb), ('staff', a)]
        errs = []
        for role, cl in roles:
            for u in urls:
                if u.endswith('/logout') or u.endswith('/account/logout'):
                    continue
                r = cl.get(u)
                if r.status >= 500 or 'PebbleException' in r.text or 'Error occurred' in r.text:
                    errs.append((role, u, r.status, r.text[:200]))
        after_cs = checksums()
        changed = [t for t in before if before[t] != after_cs.get(t)]
        print('info: tables changed by the GET crawl (view counters, read marks, ...):', changed)
        check('crawl: no 5xx / Pebble errors', not errs, errs)
        check('crawl: user still logged in, staff still in HK', 'newbie' in nb.get('/me').text and csrf(a.get(HK).text) is not None)
        # GET logout must not log out
        nb.get('/account/logout')
        check('GET /account/logout does not log out', nb.get('/me').status == 200)
        log = web.log()
        check('web stdout log has no ERROR / exception', 'ERROR' not in log and 'Exception' not in log,
              [l for l in log.split('\n') if 'ERROR' in l or 'Exception' in l][:10])
        check('error.web.log empty', web.error_log() == '', web.error_log()[:2000])
        check('game error.log empty', game.error_log() == '', game.error_log()[:2000])
finally:
    drop_db(DB)

print('\n%d failures' % len(fails), fails)
sys.exit(1 if fails else 0)
