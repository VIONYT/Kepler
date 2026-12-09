#!/usr/bin/env python3
"""Kepler-Web homes e2e: view (guest/owner/hidden), edit session, web store purchases (credits, transaction log,
RCON refresh_credits to a logged in v14 client, too few credits, parallel buys), inventory, placing/removing/saving,
notes, guestbook (XSS, private, delete rights), rating, widget paging, IDOR attempts by another user."""
import html, json, os, sys, threading
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_homes'
fails = []


def check(name, cond, info=''):
    print('%-70s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else str(info)[:900]))
    if not cond:
        fails.append(name)


def q(s):
    return sql(DB, s).strip()


def n(s):
    return int(q(s).split()[-1])


def login(web, name):
    w = WebClient(web.port)
    r = w.post_form('/account/submit', {'username': name, 'password': 'secret123'})
    assert r.status == 302 and r.location == '/me', r
    return w


def items(uid, where='1'):
    return n("SELECT COUNT(*) FROM cms_stickers WHERE user_id=%d AND %s" % (uid, where))


def credits(uid):
    return n("SELECT credits FROM users WHERE id=%d" % uid)


def item_of(uid, data, placed):
    return n("SELECT s.id FROM cms_stickers s JOIN cms_stickers_catalogue c ON c.id=s.sticker_id WHERE s.user_id=%d "
             "AND c.data='%s' AND s.is_placed=%d ORDER BY s.id LIMIT 1" % (uid, data, placed))


create_db(DB)
alice = create_web_user(DB, 'alice', 'secret123', ticket='tAlice', credits=10)
bob = create_web_user(DB, 'bob', 'secret123', credits=5)
carol = create_web_user(DB, 'carol', 'secret123', credits=0)
mod = create_web_user(DB, 'mod', 'secret123', rank=6)
hidden = create_web_user(DB, 'hidden', 'secret123')
qname = create_web_user(DB, 'x?y', 'secret123')
q("UPDATE users SET profile_visible=0 WHERE id=%d" % hidden)
q("UPDATE users SET motto='<b>motto</b>', badge='ADM', badge_active=1 WHERE id=%d" % alice)
q("INSERT INTO users_badges (user_id, badge) VALUES (%d, 'ACH_Login1'), (%d, 'HC1')" % (alice, alice))
q("INSERT INTO users_tags (user_id, tag) VALUES (%d, '<i>tag</i>')" % alice)
q("INSERT INTO messenger_friends (from_id, to_id) VALUES (%d, %d)" % (bob, alice))
create_flat(DB, alice, name='Alice <flat>')
q("INSERT INTO wordfilter (word) VALUES ('darn')")
STICKER, NOTES, BACKGROUND = 2, 13, 11334   # trax_sfx (1 credit), 5 notes (2 credits), background (3 credits)

ok = False
try:
    with Server(DB) as game, WebServer(DB, rcon_port=game.rcon_port) as web:
        g = WebClient(web.port)
        # ---- viewing
        r = g.get('/home/alice')
        check('guest views default home', r.status == 200 and 'MY PROFILE' in r.text and 'id="viewmode"' in r.text, r)
        check('default home: notes, stickers, rooms (escaped)', 'Welcome to a brand new Habbo Home page!' in r.text and
              's_paper_clip_1' in r.text and 'Alice &lt;flat&gt;' in r.text and 'Alice <flat>' not in r.text, r.text[-3000:])
        check('profile: motto escaped, badge, tag escaped', '&lt;b&gt;motto&lt;/b&gt;' in r.text and 'album1584/ADM.gif' in r.text
              and '&lt;i&gt;tag&lt;/i&gt;' in r.text, r.text)
        check('guest: no edit button', 'start-editing-form' not in r.text)
        check('/home/<id>/id works', g.get('/home/%d/id' % alice).status == 200)
        check('/home (frontpage route) still frontpage', g.get('/home').status == 200 and 'MY PROFILE' not in g.get('/home').text)
        check('unknown user 404', g.get('/home/nobody').status == 404 and g.get('/home/99999/id').status == 404)
        check('bad id path 404', g.get('/home/abc/id').status == 404 and g.get('/home/alice/x/y').status == 404)
        check('hidden profile 404 for guest', g.get('/home/hidden').status == 404)
        m = login(web, 'mod')
        check('hidden profile visible to moderator', m.get('/home/hidden').status == 200)
        check('nothing stored by viewing', n("SELECT COUNT(*) FROM homes_details") == 0 and items(alice) == 0)

        # ---- guest / GET refusals
        r = g.post_form('/myhabbo/startSession/%d' % alice, {})
        check('guest start editing refused', r.text == '' and n("SELECT COUNT(*) FROM homes_edit_sessions") == 0, r)
        r = g.post_form('/myhabbo/store/purchase_stickers', {'selectedId': STICKER})
        check('guest purchase refused', r.text == '', r)

        a = login(web, 'alice')
        r = a.get('/home/alice')
        check('owner sees edit button (POST form)', 'start-editing-form' in r.text and 'method="post"' in r.text)
        r = a.get('/myhabbo/startSession/%d' % alice)
        check('GET startSession refused', r.text == '' and n("SELECT COUNT(*) FROM homes_edit_sessions") == 0, r)
        r = a.post_form('/myhabbo/startSession/%d' % alice, {})
        check('POST startSession -> redirect to own home (id URL)', r.status == 302 and r.location.endswith('/home/%d/id' % alice), r)
        check('default home created (9 placed + 4 inventory widgets)', items(alice, 'is_placed=1') == 9 and items(alice, 'is_placed=0') == 4,
              q("SELECT * FROM cms_stickers"))
        r = a.post_form('/myhabbo/startSession/%d' % alice, {})
        check('second start does not duplicate default items', items(alice) == 13)
        r = a.get('/home/alice')
        check('edit mode page', r.status == 200 and 'id="editmode"' in r.text and 'cancel-editing-form' in r.text and 'edit-menu' in r.text, r)

        # ---- web store
        r = a.get('/myhabbo/store/main')
        check('store main', r.status == 200 and 'webstore-item-list' in r.text and 'Alhambra' in r.text and r.headers.get('X-JSON'), r)
        r = a.post_form('/myhabbo/store/items', {'subCategoryId': 102})
        check('store items of category', 'webstore-item-%d' % STICKER in r.text, r.text[:500])
        r = a.post_form('/myhabbo/store/preview', {'productId': BACKGROUND})
        check('store preview (bg X-JSON)', 'bgCssClass' in (r.headers.get('X-JSON') or '') and '3 credits' in r.text, r.headers)
        r = a.post_form('/myhabbo/store/purchase_confirm', {'productId': STICKER})
        check('purchase confirm', 'webstore-confirm-submit' in r.text, r.text)
        c = login(web, 'carol')
        r = c.post_form('/myhabbo/store/purchase_confirm', {'productId': STICKER})
        check('purchase confirm: not enough credits', 'You do not have enough credits' in r.text, r.text)

        # finding: the game server checks its cached balance, so no web purchases while in the hotel
        v14 = V14Client().connect(port=game.port)
        v14.login_sso('tAlice')
        v14.recv_all()
        check('alice in hotel (is_online=1)', n("SELECT is_online FROM users WHERE id=%d" % alice) == 1)
        r = a.post_form('/myhabbo/store/purchase_confirm', {'productId': STICKER})
        check('in hotel: confirm says leave the hotel', 'leave the hotel' in r.text and 'webstore-confirm-submit' not in r.text, r.text)
        r = a.post_form('/myhabbo/store/purchase_stickers', {'selectedId': STICKER})
        check('in hotel: web store purchase refused', r.text == '' and credits(alice) == 10 and items(alice, 'sticker_id=%d' % STICKER) == 0, r)
        r = a.post_form('/habboclub/habboclub_subscribe', {'optionNumber': 1})
        check('in hotel: club purchase refused', 'leave the hotel' in r.text and credits(alice) == 10 and
              n("SELECT club_expiration FROM users WHERE id=%d" % alice) == 0, r.text)
        r = a.get('/grouppurchase/group_create_form')
        check('in hotel: group create form says leave the hotel', 'leave the hotel' in r.text, r.text)  # group.purchase.cost default 20
        v14.close()
        for _ in range(50):
            if n("SELECT is_online FROM users WHERE id=%d" % alice) == 0:
                break
            time.sleep(0.1)
        r = a.post_form('/myhabbo/store/purchase_stickers', {'selectedId': STICKER})
        check('left hotel: buy sticker OK', r.text == 'OK' and credits(alice) == 9 and items(alice, 'sticker_id=%d' % STICKER) == 1, r)
        check('transaction logged', q("SELECT credit_cost, amount, description FROM users_transactions WHERE user_id=%d" % alice)
              .split('\n')[-1].startswith('1\t1\tWeb store: Trax Sfx purchase'), q("SELECT * FROM users_transactions"))
        r = a.post_form('/myhabbo/store/purchase_stickie_notes', {'selectedId': NOTES})
        check('buy notes: 5 notes for 2 credits', r.text == 'OK' and credits(alice) == 7 and items(alice, 'sticker_id=%d' % NOTES) == 5 + 3, r)
        r = a.post_form('/myhabbo/store/purchase_backgrounds', {'selectedId': BACKGROUND})
        check('buy background', r.text == 'OK' and credits(alice) == 4, r)
        r = a.post_form('/myhabbo/store/purchase_stickers', {'selectedId': NOTES})
        check('wrong product type refused', r.text == '' and credits(alice) == 4, r)
        r = a.post_form('/myhabbo/store/purchase_stickers', {'selectedId': 10200})
        check('widgets are not sold', r.text == '' and credits(alice) == 4, r)
        r = a.get('/myhabbo/store/purchase_stickers?selectedId=%d' % STICKER)
        check('GET purchase refused', r.text == '' and credits(alice) == 4, r)
        r = c.post_form('/myhabbo/store/purchase_stickers', {'selectedId': STICKER})
        check('carol (0 credits) cannot buy', r.text == '' and credits(carol) == 0 and items(carol) == 0 and
              n("SELECT COUNT(*) FROM users_transactions WHERE user_id=%d" % carol) == 0, r)
        # finding: free products only once
        FREE_BG = 276
        r = c.post_form('/myhabbo/store/purchase_backgrounds', {'selectedId': FREE_BG})
        check('free background: first buy OK', r.text == 'OK' and items(carol, 'sticker_id=%d' % FREE_BG) == 1, r)
        r = c.post_form('/myhabbo/store/purchase_confirm', {'productId': FREE_BG})
        check('free background owned: confirm says so', 'already have' in r.text and 'webstore-confirm-submit' not in r.text, r.text)
        rs = [c.post_form('/myhabbo/store/purchase_backgrounds', {'selectedId': FREE_BG}).text for _ in range(5)]
        check('free background: repeat buys refused', rs == [''] * 5 and items(carol, 'sticker_id=%d' % FREE_BG) == 1 and
              n("SELECT COUNT(*) FROM users_transactions WHERE user_id=%d" % carol) == 1, rs)
        q("DELETE FROM cms_stickers WHERE user_id=%d" % carol)
        q("UPDATE users SET credits=3 WHERE id=%d" % bob)
        b = login(web, 'bob')
        results = []
        ts = [threading.Thread(target=lambda: results.append(b.post_form('/myhabbo/store/purchase_backgrounds', {'selectedId': BACKGROUND}).text))
              for _ in range(6)]
        [t.start() for t in ts]
        [t.join() for t in ts]
        check('6 parallel buys with credits for 1: exactly one, balance 0', results.count('OK') == 1 and credits(bob) == 0 and
              items(bob) == 1, (results, credits(bob), items(bob)))
        q("UPDATE cms_stickers_categories SET min_rank=5 WHERE id=104")
        q("UPDATE settings SET value='x' WHERE setting='nonexistent'")
        time.sleep(31)  # watchdog reloads the catalogue
        q("UPDATE users SET credits=10 WHERE id=%d" % carol)
        r = c.post_form('/myhabbo/store/purchase_backgrounds', {'selectedId': BACKGROUND})
        check('category above own rank: not buyable', r.text == '' and credits(carol) == 10, r)
        r = c.post_form('/myhabbo/store/items', {'subCategoryId': 104})
        check('category above own rank: not listed', 'webstore-item-%d' % BACKGROUND not in r.text, r.text[:300])
        q("UPDATE cms_stickers_categories SET min_rank=1 WHERE id=104")

        # ---- inventory
        r = a.get('/myhabbo/store/inventory')
        check('inventory: sticker', r.status == 200 and 'inventory-item-' in r.text and 's_trax_sfx_pre' in r.text, r.text[-2000:])
        r = a.post_form('/myhabbo/store/inventory_items', {'type': 'notes'})
        check('inventory notes stacked x5', 'x5' in r.text, r.text)
        r = a.post_form('/myhabbo/store/inventory_items', {'type': 'widgets'})
        check('inventory widgets (no profile widget)', 'w_guestbookwidget_pre' in r.text and 'w_profilewidget_pre' not in r.text, r.text)
        sid = item_of(alice, 'trax_sfx', 0)
        r = a.post_form('/myhabbo/store/inventory_preview', {'itemId': sid, 'type': 'stickers'})
        check('inventory preview X-JSON', 's_trax_sfx_pre' in (r.headers.get('X-JSON') or ''), r.headers)

        # ---- placing
        r = a.post_form('/myhabbo/sticker/place_sticker', {'selectedStickerId': sid, 'zindex': 5})
        check('place sticker', json.loads(r.headers.get('X-JSON')) == [str(sid)] and 's_trax_sfx' in r.text and items(alice, 'id=%d AND is_placed=1' % sid) == 1, r)
        r = a.post_form('/myhabbo/sticker/place_sticker', {'selectedStickerId': sid, 'zindex': 5})
        check('place same sticker twice refused', r.text == '', r)
        wids = {}
        for wname in ['guestbookwidget', 'ratingwidget', 'friendswidget', 'badgeswidget']:
            wid = item_of(alice, wname, 0)
            wids[wname] = wid
            r = a.post_form('/myhabbo/widget/add', {'widgetId': wid, 'zindex': 9})
            check('place ' + wname, r.status == 200 and 'widget-%d' % wid in r.text and items(alice, 'id=%d AND is_placed=1' % wid) == 1, r.text[:300])
        hb = a.get('/home/alice').text
        check('badges widget shows badges', 'HC1.gif' in hb, hb[hb.find('badgelist-content'):][:300])
        check('friends widget on home shows friends', '/home/%d/id' % bob in hb[hb.find('FriendsWidget'):], hb[hb.find('FriendsWidget'):][:1500])
        note = item_of(alice, 'stickienote', 0)
        xss = '<script>alert(1)</script>[b]bold[/b] [url=javascript:alert(1)]x[/url] darn'
        r = a.post_form('/myhabbo/noteeditor/preview', {'noteText': xss, 'skin': 3})
        check('note preview escaped', '&lt;script&gt;' in r.text and '<b>bold</b>' in r.text and '<script>alert' not in r.text, r.text)
        r = a.post_form('/myhabbo/noteeditor/place', {'noteText': 'x' * 501, 'skin': 3})
        check('note > 500 chars refused', r.text == '' and items(alice, 'is_placed=1 AND sticker_id=%d' % NOTES) == 3, r)
        r = a.post_form('/myhabbo/noteeditor/place', {'noteText': xss, 'skin': 7})
        check('place note (escaped, HC skin downgraded)', r.status == 200 and '&lt;script&gt;' in r.text and 'n_skin_defaultskin' in r.text and
              items(alice, 'is_placed=1 AND sticker_id=%d' % NOTES) == 4, r.text)
        placed_note = int(r.headers.get('X-JSON'))
        r = a.post_form('/myhabbo/stickie/edit', {'stickieId': placed_note, 'skinId': 3})
        check('note skin edit', 'n_skin_metalskin' in (r.headers.get('X-JSON') or ''), r.headers)
        r = a.post_form('/myhabbo/widget/edit', {'widgetId': wids['guestbookwidget'], 'skinId': 6})
        check('widget skin edit', 'w_skin_goldenskin' in (r.headers.get('X-JSON') or ''), r.headers)
        profile = item_of(alice, 'profilewidget', 1)
        r = a.post_form('/myhabbo/widget/delete', {'widgetId': profile})
        check('profile widget cannot be removed', r.text == '' and items(alice, 'id=%d AND is_placed=1' % profile) == 1, r)
        r = a.post_form('/myhabbo/linktool/search', {'query': 'bo', 'scope': 1})
        check('link tool finds habbo', 'value="%d"' % bob in r.text and 'type="habbo"' in r.text, r.text)
        r = a.post_form('/myhabbo/linktool/search', {'query': 'alice', 'scope': 2})
        check('link tool finds room (escaped)', 'Alice &lt;flat&gt;' in r.text, r.text)

        # ---- IDOR: carol with her own edit session against alice's items
        c.post_form('/myhabbo/startSession/%d' % carol, {})
        check('startSession for another id only edits own home', n("SELECT COUNT(*) FROM homes_edit_sessions WHERE user_id=%d" % carol) == 1 and
              n("SELECT COUNT(*) FROM homes_edit_sessions WHERE user_id=%d" % alice) == 1)
        alice_sticker2 = item_of(alice, 'stickienote', 0)
        r = c.post_form('/myhabbo/noteeditor/place', {'noteText': 'hi', 'skin': 1})
        check('carol has no notes: place refused', r.text == '', r)
        for path, data in [('/myhabbo/sticker/place_sticker', {'selectedStickerId': alice_sticker2}),
                           ('/myhabbo/sticker/remove_sticker', {'stickerId': sid}),
                           ('/myhabbo/widget/delete', {'widgetId': wids['friendswidget']}),
                           ('/myhabbo/widget/edit', {'widgetId': wids['guestbookwidget'], 'skinId': 2}),
                           ('/myhabbo/stickie/edit', {'stickieId': placed_note, 'skinId': 2}),
                           ('/myhabbo/stickie/delete', {'stickieId': placed_note}),
                           ('/myhabbo/rating/reset_ratings', {'ratingId': wids['ratingwidget']}),
                           ('/myhabbo/guestbook/configure', {'widgetId': wids['guestbookwidget']})]:
            r = c.post_form(path, data)
            check('IDOR refused: ' + path, r.text == '', r.text[:200])
        before = q("SELECT id, x, y, z, skin_id, is_placed, extra_data FROM cms_stickers WHERE user_id=%d ORDER BY id" % alice)
        r = c.post_form('/myhabbo/save', {'stickers': '%d:1,2,3' % sid, 'stickienotes': '%d:1,2,3' % placed_note,
                                          'widgets': '%d:1,2,3' % wids['friendswidget'], 'background': '%d:x' % item_of(alice, 'bg_NSPCC_parkscene_bg', 0)})
        check('carol save with alice ids: alice unchanged', before == q("SELECT id, x, y, z, skin_id, is_placed, extra_data FROM cms_stickers WHERE user_id=%d ORDER BY id" % alice)
              and q("SELECT background FROM homes_details WHERE user_id=%d" % alice).endswith('bg_pattern_abstract2'),
              (before, q("SELECT id, x, y, z, skin_id, is_placed, extra_data FROM cms_stickers WHERE user_id=%d ORDER BY id" % alice), q("SELECT * FROM homes_details")))
        r = c.get('/home/alice')
        check('carol viewing alice: view mode only', 'id="viewmode"' in r.text and 'start-editing-form' not in r.text)

        # ---- save
        bg = item_of(alice, 'bg_NSPCC_parkscene_bg', 0)
        r = a.get('/myhabbo/save?stickers=%d:1,2,3' % sid)
        check('GET save refused', r.text == '' and n("SELECT x FROM cms_stickers WHERE id=%d" % sid) == 20, r)
        r = a.post_form('/myhabbo/save', {'stickers': '%d:100,200,7/garbage/%d:5,5' % (sid, sid), 'stickienotes': '%d:-50,99999,3' % placed_note,
                                          'widgets': '%d:300,400,8' % wids['friendswidget'], 'background': '%d:b_x' % bg})
        check('save responds with redirect script (id URL)', 'waitAndGo("http' in r.text and '/home/%d/id' % alice in r.text, r.text)
        check('save: positions', q("SELECT x, y, z FROM cms_stickers WHERE id=%d" % sid).split('\n')[-1] == '100\t200\t7' and
              q("SELECT x, y, z FROM cms_stickers WHERE id=%d" % placed_note).split('\n')[-1] == '0\t1400\t3' and
              q("SELECT x, y FROM cms_stickers WHERE id=%d" % wids['friendswidget']).split('\n')[-1] == '300\t400')
        check('save: background', q("SELECT background FROM homes_details WHERE user_id=%d" % alice).endswith('bg_NSPCC_parkscene_bg'))
        check('save ends edit session', n("SELECT COUNT(*) FROM homes_edit_sessions WHERE user_id=%d" % alice) == 0)
        r = a.post_form('/myhabbo/sticker/remove_sticker', {'stickerId': sid})
        check('edit action without edit session refused', r.text == '' and items(alice, 'id=%d AND is_placed=1' % sid) == 1, r)

        r = g.get('/home/alice')
        check('guest view after edit: bg, sticker, note escaped, widgets', 'b_bg_NSPCC_parkscene_bg' in r.text and 's_trax_sfx' in r.text and
              '&lt;script&gt;alert(1)&lt;/script&gt;<b>bold</b>' in r.text and '<script>alert(1)' not in r.text and
              'href="javascript' not in r.text and 'GuestbookWidget' in r.text and 'RatingWidget(0,' in r.text, r.text[-4000:])
        check('note wordfiltered for everyone', 'darn' not in r.text.split('stickie-markup')[-1][:400] or 'bobba' in r.text)

        # ---- guestbook
        gb = wids['guestbookwidget']
        r = g.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': 'hi'})
        check('guest guestbook post refused', r.text == '' and n("SELECT COUNT(*) FROM cms_guestbook_entries") == 0, r)
        r = b.post_form('/myhabbo/guestbook/preview', {'message': '<img src=x onerror=alert(1)>[b]hey[/b]'})
        check('guestbook preview escaped', '&lt;img' in r.text and '<b>hey</b>' in r.text and '<img src=x' not in r.text, r.text)
        r = b.get('/myhabbo/guestbook/add?widgetId=%d&message=x' % gb)
        check('GET guestbook add refused', r.text == '', r)
        r = b.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': '<img src=x onerror=alert(1)>[b]hey[/b] darn ' + 'y' * 300})
        bob_entry = n("SELECT MAX(id) FROM cms_guestbook_entries")
        check('bob posts (escaped, cut to 200)', 'guestbook-entry-%d' % bob_entry in r.text and '&lt;img' in r.text and
              n("SELECT LENGTH(message) FROM cms_guestbook_entries WHERE id=%d" % bob_entry) == 200, r.text)
        r = c.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': 'carol was here'})
        carol_entry = n("SELECT MAX(id) FROM cms_guestbook_entries")
        check('carol posts on public guestbook', carol_entry > bob_entry, r)
        # finding: guestbook flood control (10 s, 20 per day per guestbook)
        r = c.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': 'carol again'})
        check('flood: second post within 10 s refused', r.text == '' and n("SELECT COUNT(*) FROM cms_guestbook_entries") == 2, r)
        q("UPDATE cms_guestbook_entries SET created_at = created_at - INTERVAL 1 MINUTE")
        q("INSERT INTO cms_guestbook_entries (user_id, home_id, message, created_at) SELECT %d, %d, 'old', NOW() - INTERVAL 1 HOUR FROM seq_1_to_19" % (carol, alice))
        r = c.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': 'carol 21st'})
        check('flood: 21st post in a day refused', r.text == '', r)
        q("DELETE FROM cms_guestbook_entries WHERE message='old'")
        r = c.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': 'carol after a minute'})
        check('flood: post after 10 s allowed', 'carol after a minute' in r.text, r)
        q("DELETE FROM cms_guestbook_entries WHERE message='carol after a minute'")
        r = c.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': '   '})
        check('blank message refused', r.text == '' and n("SELECT COUNT(*) FROM cms_guestbook_entries") == 2, r)
        r = c.post_form('/myhabbo/guestbook/remove', {'widgetId': gb, 'entryId': bob_entry})
        check('carol cannot delete bob\'s entry', r.text == '' and n("SELECT COUNT(*) FROM cms_guestbook_entries WHERE id=%d" % bob_entry) == 1, r)
        r = g.get('/home/alice')
        check('guest sees entries (escaped, wordfiltered)', 'carol was here' in r.text and '&lt;img src=x' in r.text and
              '<img src=x' not in r.text and ' darn ' not in r.text, r.text[-3000:])
        r = c.get('/home/alice')
        check('carol sees delete button only on own entry', 'gbentry-delete-%d' % carol_entry in r.text and 'gbentry-delete-%d' % bob_entry not in r.text)
        r = a.get('/home/alice')
        check('owner sees delete buttons on all entries', 'gbentry-delete-%d' % carol_entry in r.text and 'gbentry-delete-%d' % bob_entry in r.text)
        r = c.post_form('/myhabbo/guestbook/remove', {'widgetId': gb, 'entryId': carol_entry})
        check('author deletes own entry', 'GuestbookWidget' in r.text and n("SELECT COUNT(*) FROM cms_guestbook_entries WHERE id=%d" % carol_entry) == 0, r)
        r = a.post_form('/myhabbo/guestbook/configure', {'widgetId': gb})
        check('owner sets guestbook private', 'guestbook-type' in r.text and q("SELECT extra_data FROM cms_stickers WHERE id=%d" % gb).endswith('private'), r)
        r = c.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': 'not a friend'})
        check('private guestbook: non-friend refused', r.text == '' and n("SELECT COUNT(*) FROM cms_guestbook_entries") == 1, r)
        q("UPDATE cms_guestbook_entries SET created_at = created_at - INTERVAL 1 MINUTE")
        r = b.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': 'friend post'})
        check('private guestbook: friend allowed', 'friend post' in r.text, r)
        r = a.post_form('/myhabbo/guestbook/remove', {'widgetId': gb, 'entryId': bob_entry})
        check('owner deletes bob\'s entry', n("SELECT COUNT(*) FROM cms_guestbook_entries WHERE id=%d" % bob_entry) == 0, r)
        q("UPDATE cms_stickers SET is_placed=0 WHERE id=%d" % gb)
        r = b.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': 'unplaced'})
        check('unplaced guestbook: post refused', r.text == '', r)
        q("UPDATE cms_stickers SET is_placed=1 WHERE id=%d" % gb)

        # ---- rating
        rw = wids['ratingwidget']
        r = b.post_form('/myhabbo/rating/rate', {'ratingId': rw, 'givenRate': 4})
        check('bob rates 4', 'Average rating: 4' in r.text and n("SELECT COUNT(*) FROM homes_ratings") == 1, r.text)
        r = b.post_form('/myhabbo/rating/rate', {'ratingId': rw, 'givenRate': 1})
        check('second vote refused', r.text == '' and n("SELECT rating FROM homes_ratings") == 4, r)
        r = c.post_form('/myhabbo/rating/rate?ratingId=%d&givenRate=6' % rw, {})
        check('rating 6 refused', r.text == '' and n("SELECT COUNT(*) FROM homes_ratings") == 1, r)
        r = a.post_form('/myhabbo/rating/rate', {'ratingId': rw, 'givenRate': 5})
        check('own home rating refused', r.text == '', r)
        r = c.post_form('/myhabbo/rating/rate?ratingId=%d&givenRate=1' % rw, {})
        check('carol rates 1 (query params), average 2', 'Average rating: 2' in r.text and '1 users voted 4 or better' in r.text, r.text)
        r = g.post_form('/myhabbo/rating/rate', {'ratingId': rw, 'givenRate': 5})
        check('guest rating refused', r.text == '', r)
        r = a.post_form('/myhabbo/rating/reset_ratings', {'ratingId': rw})
        check('owner resets ratings', n("SELECT COUNT(*) FROM homes_ratings") == 0 and '0 votes total' in r.text, r.text)

        # ---- widget habblets
        r = g.post_form('/myhabbo/badgelist/badgepaging', {'widgetId': wids['badgeswidget'], 'pageNumber': 1})
        check('badge paging (guest)', 'HC1.gif' in r.text, r.text)
        r = g.post_form('/myhabbo/avatarlist/friendsearchpaging', {'widgetId': wids['friendswidget'], 'pageNumber': 1, 'searchString': 'bo'})
        check('friend paging + search (guest)', '/home/%d/id' % bob in r.text and '>bob<' in r.text, r.text)
        r = g.post_form('/myhabbo/avatarlist/friendsearchpaging', {'widgetId': wids['friendswidget'], 'searchString': 'zzz'})
        check('friend search no result', 'No friends found.' in r.text, r.text)
        r = g.post_form('/myhabbo/avatarlist/avatarinfo', {'anAccountId': bob})
        check('avatar info', 'View Habbo page' in r.text and '>bob<' in r.text, r.text)
        r = g.post_form('/myhabbo/avatarlist/avatarinfo', {'anAccountId': hidden})
        check('avatar info of hidden profile refused', r.text == '', r)
        r = g.post_form('/myhabbo/badgelist/badgepaging', {'widgetId': wids['friendswidget']})
        check('paging with wrong widget kind refused', r.text == '', r)
        q("UPDATE users SET profile_visible=0 WHERE id=%d" % alice)
        r = g.post_form('/myhabbo/badgelist/badgepaging', {'widgetId': wids['badgeswidget'], 'pageNumber': 1})
        check('hidden home: widget data refused for guests', r.text == '' and g.get('/home/alice').status == 404, r)
        r = a.get('/home/alice')
        check('hidden home: owner still sees own home', r.status == 200 and 'start-editing-form' in r.text, r)
        r = a.post_form('/myhabbo/startSession/%d' % alice, {})
        check('hidden home: owner can edit', r.status == 302 and a.get(r.location).status == 200 and 'id="editmode"' in a.get('/home/alice').text, r)
        a.post_form('/myhabbo/cancel/%d' % alice, {})
        q("UPDATE users SET profile_visible=1 WHERE id=%d" % alice)

        # finding: banned owner: home and widgets hidden alike (staff excepted)
        q("INSERT INTO users_bans (ban_type, banned_value, message, banned_until) VALUES ('USER_ID', '%d', 'x', UNIX_TIMESTAMP() + 3600)" % alice)
        check('banned owner: home 404', g.get('/home/alice').status == 404 and b.get('/home/alice').status == 404)
        q("UPDATE cms_guestbook_entries SET created_at = created_at - INTERVAL 1 MINUTE")
        r = b.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': 'banned home post'})
        check('banned owner: guestbook post refused', r.text == '' and n("SELECT COUNT(*) FROM cms_guestbook_entries WHERE message='banned home post'") == 0, r)
        r = b.post_form('/myhabbo/rating/rate', {'ratingId': rw, 'givenRate': 5})
        check('banned owner: rating refused', r.text == '' and n("SELECT COUNT(*) FROM homes_ratings") == 0, r)
        r = g.post_form('/myhabbo/badgelist/badgepaging', {'widgetId': wids['badgeswidget'], 'pageNumber': 1})
        check('banned owner: badge paging refused', r.text == '', r)
        r = g.post_form('/myhabbo/avatarlist/friendsearchpaging', {'widgetId': wids['friendswidget'], 'pageNumber': 1})
        check('banned owner: friend paging refused', r.text == '', r)
        r = b.post_form('/myhabbo/avatarlist/avatarinfo', {'anAccountId': alice})
        check('banned owner: avatar info refused', r.text == '', r)
        check('banned owner: staff still sees home and widgets', m.get('/home/alice').status == 200 and
              'HC1.gif' in m.post_form('/myhabbo/badgelist/badgepaging', {'widgetId': wids['badgeswidget'], 'pageNumber': 1}).text)
        q("DELETE FROM users_bans")

        # finding: v14 names may contain '?': redirects use the id URL
        xy = login(web, 'x?y')
        r = xy.post_form('/myhabbo/startSession/%d' % qname, {})
        check("name with '?': startSession redirect resolves", r.status == 302 and r.location.endswith('/home/%d/id' % qname) and
              'id="editmode"' in xy.get(r.location).text, r)
        r = xy.post_form('/myhabbo/save', {'background': ''})
        check("name with '?': save redirect is the id URL", '/home/%d/id' % qname in r.text, r.text)

        # ---- cancel + limit
        a.post_form('/myhabbo/startSession/%d' % alice, {})
        r = a.get('/myhabbo/cancel/%d' % alice)
        check('GET cancel refused', n("SELECT COUNT(*) FROM homes_edit_sessions WHERE user_id=%d" % alice) == 1, r)
        r = a.post_form('/myhabbo/cancel/%d' % alice, {})
        check('POST cancel ends session', r.status == 302 and n("SELECT COUNT(*) FROM homes_edit_sessions WHERE user_id=%d" % alice) == 0, r)
        q("INSERT INTO cms_stickers (user_id, sticker_id, is_placed) SELECT %d, %d, 1 FROM seq_1_to_200" % (carol, STICKER))
        q("INSERT INTO cms_stickers (user_id, sticker_id, is_placed) VALUES (%d, %d, 0)" % (carol, STICKER))
        c.post_form('/myhabbo/startSession/%d' % carol, {})
        r = c.post_form('/myhabbo/sticker/place_sticker', {'selectedStickerId': item_of(carol, 'trax_sfx', 0)})
        check('sticker limit (200) enforced', r.text == '', r)

        check('web error log empty', web.error_log() == '', web.error_log()[-3000:])
        check('game error log empty', game.error_log() == '', game.error_log()[-3000:])
        ok = not fails
finally:
    drop_db(DB)

print('\n%d failures: %s' % (len(fails), fails) if fails else '\nALL OK')
sys.exit(0 if ok else 1)
