#!/usr/bin/env python3
"""Kepler-Web groups + discussion forums e2e: purchase (credits, transaction log, RCON refresh_credits, parallel buys),
group pages (alias, 404s, XSS), settings/badge/room (owner only), join/leave/requests, member management (ranks,
IDOR), favourite group -> v14 client GROUP_BADGES (309) via RCON refreshgroupperms/refreshgroup/groupdeleted, forums
(threads, replies, captcha, flood, BBCode/XSS, wordfilter on read, private forum, permissions, moderation, paging,
read tracking, views), group edit mode (stickers from the inventory), group guestbook, deletion."""
import gzip, html, json, os, sys, threading, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_groups'
fails = []


def check(name, cond, info=''):
    print('%-74s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else str(info)[:900]))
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


def credits(uid):
    return n("SELECT credits FROM users WHERE id=%d" % uid)


def captcha(web, w):
    r = w.get('/captcha.jpg?t=%d' % time.time())
    assert r.status == 200, r
    data = json.loads(gzip.decompress(open(os.path.join(web.dir, 'tmp', w.cookie('HTTPSESSID')), 'rb').read()))
    return data['captcha-text']


def badges(body):
    r = Reader(body)
    cnt = r.int()
    return {r.int(): r.string() for _ in range(cnt)}


def member(uid, gid):
    return q("SELECT member_rank, is_pending FROM groups_memberships WHERE user_id=%d AND group_id=%d" % (uid, gid))


create_db(DB)
alice = create_web_user(DB, 'alice', 'secret123', ticket='tAlice', credits=50)
bob = create_web_user(DB, 'bob', 'secret123', ticket='tBob', credits=50)
carol = create_web_user(DB, 'carol', 'secret123', credits=5)
dave = create_web_user(DB, 'dave', 'secret123', credits=0)
mod = create_web_user(DB, 'mod', 'secret123', rank=6)
erin = create_web_user(DB, 'erin', 'secret123', credits=100)
alice_room = create_flat(DB, alice, name='Alice <flat>')
bob_room = create_flat(DB, bob, name='Bob flat')
q("INSERT INTO wordfilter (word) VALUES ('darn')")
q("INSERT INTO settings (setting, value) VALUES ('discussions.replies.per.page', '3'), ('discussions.per.page', '2'), "
  "('max.connections.per.ip', '10') ON DUPLICATE KEY UPDATE value = VALUES(value)")
STICKER = 2

ok = False
try:
    with Server(DB) as game, WebServer(DB, rcon_port=game.rcon_port) as web:
        g = WebClient(web.port)
        a, b, c, d, m, e = (login(web, x) for x in ('alice', 'bob', 'carol', 'dave', 'mod', 'erin'))

        # ---- purchase
        r = g.post_form('/grouppurchase/purchase_ajax', {'name': 'Guest group', 'description': ''})
        check('guest purchase refused', r.text == '' and n("SELECT COUNT(*) FROM groups_details") == 0, r)
        r = c.get('/grouppurchase/group_create_form')
        check('create form: not enough credits (carol, 5 < 20)', "You don't have enough Credits" in r.text, r.text)
        r = a.get('/grouppurchase/group_create_form')
        check('create form shows price', 'Price: <b>20 Credits</b>' in r.text and '<b>50 Credits</b>' in r.text, r.text)
        r = a.post_form('/grouppurchase/purchase_confirmation', {'name': '<b>X</b>'})
        check('confirmation: name escaped', '&lt;b&gt;X&lt;/b&gt;' in r.text and '<b>X</b>' not in r.text, r.text)
        r = a.get('/grouppurchase/purchase_ajax?name=Get&description=')
        check('GET purchase refused', r.text == '' and n("SELECT COUNT(*) FROM groups_details") == 0, r)
        for name, desc, label in [('', 'x', 'empty name'), ('n' * 31, '', 'name > 30'), ('ok', 'd' * 256, 'description > 255'),
                                  ('\x01\x02', '', 'control chars only')]:
            r = a.post_form('/grouppurchase/purchase_ajax', {'name': name, 'description': desc})
            check('purchase refused: ' + label, 'purchase-result-error' in r.text and n("SELECT COUNT(*) FROM groups_details") == 0
                  and credits(alice) == 50, r.text)

        v14a = V14Client().connect(port=game.port)
        v14a.login_sso('tAlice')
        v14a.recv_all()
        # homes review finding: no web purchases while in the hotel (the game server caches the balance)
        r = a.post_form('/grouppurchase/purchase_ajax', {'name': 'Alice in hotel', 'description': ''})
        check('in hotel: group purchase refused', 'leave the hotel' in r.text and credits(alice) == 50 and
              n("SELECT COUNT(*) FROM groups_details") == 0, r.text)
        v14a.close()
        for _ in range(50):
            if n("SELECT is_online FROM users WHERE id=%d" % alice) == 0:
                break
            time.sleep(0.1)
        r = a.post_form('/grouppurchase/purchase_ajax', {'name': 'Alice <Group>\x02', 'description': 'About <i>us</i>\r\nline2'})
        gid = n("SELECT MAX(id) FROM groups_details")
        check('alice buys a group', 'Alice &lt;Group&gt;' in r.text and '/groups/%d/id' % gid in r.text and
              "updateHabboCreditAmounts('30')" in r.text and credits(alice) == 30, r.text)
        check('group row (control chars stripped, owner)', q("SELECT name, owner_id, group_type FROM groups_details WHERE id=%d" % gid)
              .split('\n')[-1] == 'Alice <Group>\t%d\t0' % alice, q("SELECT * FROM groups_details"))
        check('group widgets created (guestbook, info placed, member list in inventory)',
              q("SELECT c.data, s.is_placed, s.user_id FROM cms_stickers s JOIN cms_stickers_catalogue c ON c.id = s.sticker_id "
                "WHERE s.group_id=%d ORDER BY c.data" % gid).split('\n') ==
              ['groupinfowidget\t1\t0', 'guestbookwidget\t1\t0', 'memberwidget\t0\t0'], q("SELECT c.data, s.is_placed, s.user_id FROM cms_stickers s JOIN cms_stickers_catalogue c ON c.id = s.sticker_id WHERE s.group_id=%d ORDER BY c.data" % gid))
        check('transaction logged', q("SELECT credit_cost, description FROM users_transactions WHERE user_id=%d" % alice)
              .split('\n')[-1] == '20\tGroup purchase: Alice <Group>', q("SELECT * FROM users_transactions"))
        r = c.post_form('/grouppurchase/purchase_ajax', {'name': 'Carol group', 'description': ''})
        check('carol (5 credits) cannot buy', 'purchase-result-error' in r.text and credits(carol) == 5 and
              n("SELECT COUNT(*) FROM groups_details WHERE owner_id=%d" % carol) == 0, r.text)

        results = []
        threads = [threading.Thread(target=lambda: results.append(e.post_form('/grouppurchase/purchase_ajax',
                                                                              {'name': 'Erin', 'description': ''}).text)) for _ in range(6)]
        [t.start() for t in threads]
        [t.join() for t in threads]
        check('6 parallel buys with 100 credits: exactly 5 groups, 0 credits left', credits(erin) == 0 and
              n("SELECT COUNT(*) FROM groups_details WHERE owner_id=%d" % erin) == 5 and
              n("SELECT COUNT(*) FROM users_transactions WHERE user_id=%d" % erin) == 5, (credits(erin), results))
        r = b.post_form('/grouppurchase/purchase_ajax', {'name': 'Bob group', 'description': ''})
        bgid = n("SELECT MAX(id) FROM groups_details")
        check('bob buys a group', credits(bob) == 30 and n("SELECT owner_id FROM groups_details WHERE id=%d" % bgid) == bob, r.text)

        # ---- pages
        r = g.get('/groups/%d/id' % gid)
        check('guest views group page', r.status == 200 and 'Alice &lt;Group&gt;' in r.text and 'Alice <Group>' not in r.text
              and 'GroupInfoWidget' in r.text and 'GuestbookWidget' in r.text, r)
        check('description escaped', 'About &lt;i&gt;us&lt;/i&gt;' in r.text, r.text)
        check('guest: no join/edit controls', 'join-group-button' not in r.text and 'start-editing-form' not in r.text)
        for path in ['/groups/999/id', '/groups/nobody', '/groups/abc/id', '/groups/a.b', '/groups/actions', '/groups/%d/id/x' % gid,
                     '/groups/%d/id/discussions/abc/id' % gid, '/groups/%d/id/discussions/99999/id' % gid, '/groups/9999999999/id']:
            r = g.get(path)
            check('404 ' + path, r.status == 404, r)

        # ---- settings (owner only)
        r = b.post_form('/groups/actions/group_settings', {'groupId': gid})
        check('settings dialog refused for non-owner', r.text == '', r)
        r = a.post_form('/groups/actions/group_settings', {'groupId': gid})
        check('settings dialog for owner (own rooms listed, escaped)', 'group-settings-form' in r.text and 'Alice &lt;flat&gt;' in r.text
              and 'Bob flat' not in r.text, r.text[:300])
        r = a.post_form('/groups/actions/check_group_url', {'url': 'bad alias!'})
        check('check url: invalid alias', 'only contain letters' in r.text, r.text)
        r = a.post_form('/groups/actions/check_group_url', {'url': 'alicegroup'})
        check('check url: free alias', '/groups/alicegroup' in r.text, r.text)
        base = {'groupId': gid, 'name': 'Alice <Group>', 'description': 'About <i>us</i>', 'type': 0, 'forumType': 0,
                'newTopicPermission': 0, 'roomId': ''}
        r = b.post_form('/groups/actions/update_group_settings', dict(base, name='Hacked'))
        check('update settings by non-owner refused', r.text == '' and q("SELECT name FROM groups_details WHERE id=%d" % gid)
              .split('\n')[-1] == 'Alice <Group>', r)
        r = a.get('/groups/actions/update_group_settings?groupId=%d&name=Hacked&description=' % gid)
        check('GET update settings refused', r.text == '', r)
        r = a.post_form('/groups/actions/update_group_settings', dict(base, url='alicegroup', roomId=bob_room))
        check('alias set, foreign room not linked', 'can not be linked' in r.text and q("SELECT alias, room_id FROM groups_details WHERE id=%d" % gid)
              .split('\n')[-1] == 'alicegroup\t0' and n("SELECT group_id FROM rooms WHERE id=%d" % bob_room) == 0, r.text)
        r = b.post_form('/groups/actions/update_group_settings', {'groupId': bgid, 'name': 'Bob group', 'description': '', 'type': 0,
                                                                   'url': 'ALICEGROUP', 'roomId': bob_room})
        check('alias taken (case-insensitive), own room linked', n("SELECT alias IS NULL FROM groups_details WHERE id=%d" % bgid) == 1
              and n("SELECT room_id FROM groups_details WHERE id=%d" % bgid) == bob_room and n("SELECT group_id FROM rooms WHERE id=%d" % bob_room) == bgid, (q("SELECT IFNULL(alias, ''), room_id FROM groups_details WHERE id=%d" % bgid), r.text))
        r = a.post_form('/groups/actions/update_group_settings', dict(base, roomId=bob_room))
        check('room of another group/user refused', n("SELECT room_id FROM groups_details WHERE id=%d" % gid) == 0 and
              n("SELECT group_id FROM rooms WHERE id=%d" % bob_room) == bgid, r.text)
        r = a.post_form('/groups/actions/update_group_settings', dict(base, url='other', roomId=alice_room, name='Alice\x02 <Group>'))
        check('alias can not be changed, own room linked, control chars stripped',
              q("SELECT alias, room_id, name FROM groups_details WHERE id=%d" % gid).split('\n')[-1] ==
              'alicegroup\t%d\tAlice  <Group>' % alice_room and n("SELECT group_id FROM rooms WHERE id=%d" % alice_room) == gid, r.text)
        a.post_form('/groups/actions/update_group_settings', dict(base, roomId=alice_room))
        # review finding: a room linked to the owner's other group is not offered and can not be taken
        q("INSERT INTO groups_details (name, description, owner_id) VALUES ('Alice G2', '', %d)" % alice)
        g2 = n("SELECT MAX(id) FROM groups_details")
        alice_room2 = create_flat(DB, alice, name='Alice second')
        q("UPDATE rooms SET group_id=%d WHERE id=%d" % (g2, alice_room2)); q("UPDATE groups_details SET room_id=%d WHERE id=%d" % (alice_room2, g2))
        r = a.post_form('/groups/actions/group_settings', {'groupId': g2})
        check('settings room list: room of own other group hidden, own linked room shown',
              'value="%d"' % alice_room not in r.text and 'value="%d"' % alice_room2 in r.text, r.text[-1500:])
        r = a.post_form('/groups/actions/update_group_settings', dict(base, groupId=g2, name='Alice G2', roomId=alice_room))
        check('taking room of own other group refused, old link kept, message says so',
              'can not be linked' in r.text and n("SELECT room_id FROM groups_details WHERE id=%d" % g2) == alice_room2 and
              n("SELECT group_id FROM rooms WHERE id=%d" % alice_room2) == g2 and n("SELECT group_id FROM rooms WHERE id=%d" % alice_room) == gid
              and n("SELECT room_id FROM groups_details WHERE id=%d" % gid) == alice_room, r.text)
        r = a.post_form('/groups/actions/update_group_settings', dict(base, groupId=g2, name='Alice G2', roomId=''))
        check('room id 0 unlinks', 'successful' in r.text and n("SELECT room_id FROM groups_details WHERE id=%d" % g2) == 0 and
              n("SELECT group_id FROM rooms WHERE id=%d" % alice_room2) == 0, r.text)
        q("DELETE FROM groups_details WHERE id=%d" % g2); q("DELETE FROM rooms WHERE id=%d" % alice_room2)
        r = g.get('/groups/%d/id' % gid)
        check('/groups/<id>/id redirects to alias', r.status == 302 and r.location.endswith('/groups/alicegroup'), r)
        r = g.get('/groups/%d/id/discussions/page/2' % gid)
        check('redirect keeps the forum path', r.status == 302 and r.location.endswith('/groups/alicegroup/discussions/page/2'), r)
        r = g.get('/groups/alicegroup')
        check('alias page with room link (escaped)', r.status == 200 and 'Alice &lt;flat&gt;' in r.text and 'roomId=%d' % alice_room in r.text, r)
        check('group alias is case-sensitive path but found', g.get('/groups/AliceGroup').status in (200, 404))

        # ---- badge
        r = b.post_form('/groups/actions/show_badge_editor', {'groupId': gid})
        check('badge editor refused for non-owner', r.text == '', r)
        r = a.post_form('/groups/actions/show_badge_editor', {'groupId': gid})
        check('badge editor with form fallback', 'badge-editor-form' in r.text and 'b0503Xs09114s05013s05015' in r.text, r.text)
        r = a.post_form('/groups/actions/update_group_badge', {'groupId': gid, 'code': '"><script>'})
        check('invalid badge code ignored', q("SELECT badge FROM groups_details WHERE id=%d" % gid).split('\n')[-1] == 'b0503Xs09114s05013s05015', r)
        r = b.post_form('/groups/actions/update_group_badge', {'groupId': gid, 'code': 'b0101Xs01'})
        check('badge change by non-owner refused', q("SELECT badge FROM groups_details WHERE id=%d" % gid).split('\n')[-1] == 'b0503Xs09114s05013s05015', r)

        # ---- membership
        r = b.get('/groups/actions/join?groupId=%d' % gid)
        check('GET join refused', r.text == '' and member(bob, gid) == '', r)
        r = b.post_form('/groups/actions/join', {'groupId': gid})
        check('bob joins open group', 'You have now joined' in r.text and member(bob, gid).endswith('1\t0'), r.text)
        r = b.post_form('/groups/actions/join', {'groupId': gid})
        check('join twice refused', r.text == '', r)
        r = a.post_form('/groups/actions/join', {'groupId': gid})
        check('owner can not join own group', r.text == '' and member(alice, gid) == '', r)
        a.post_form('/groups/actions/update_group_settings', dict(base, type=1, roomId=alice_room))
        r = c.post_form('/groups/actions/join', {'groupId': gid})
        check('carol requests membership (exclusive)', 'request has been sent' in r.text and member(carol, gid).endswith('1\t1'), r.text)
        r = c.post_form('/groups/actions/select_favorite', {'groupId': gid})
        check('pending member can not select favourite', r.text == '' and n("SELECT favourite_group FROM users WHERE id=%d" % carol) == 0, r)
        r = b.post_form('/myhabbo/groups/memberlist', {'groupId': gid, 'pageNumber': 1})
        check('memberlist refused for normal member', r.text == '', r)
        r = a.post_form('/myhabbo/groups/memberlist', {'groupId': gid, 'pageNumber': 1, 'pending': 'true'})
        check('memberlist (pending) for owner, X-JSON counts', 'group-memberlist-m-%d' % carol in r.text and
              'Pending members (1)' in (r.headers.get('X-JSON') or '') and 'Members (2)' in (r.headers.get('X-JSON') or ''), (r.headers, r.text[:500]))
        r = a.post_form('/myhabbo/groups/memberlist', {'groupId': gid, 'pageNumber': 1})
        check('memberlist (members): owner first, bob selectable', r.text.index('/home/%d/id' % alice) < r.text.index('/home/%d/id' % bob)
              and 'group-memberlist-m-%d' % bob in r.text, r.text)
        r = b.post_form('/myhabbo/groups/batch/accept', {'groupId': gid, 'targetIds': carol})
        check('accept by normal member refused', r.text == '' and member(carol, gid).endswith('1\t1'), r)
        r = a.post_form('/myhabbo/groups/batch/confirm_accept', {'groupId': gid, 'targetIds': carol})
        check('confirm accept shows group name (escaped)', 'Alice &lt;Group&gt;' in r.text, r.text)
        r = a.post_form('/myhabbo/groups/batch/accept', {'groupId': gid, 'targetIds': '%d,%d' % (carol, dave)})
        check('owner accepts carol (dave has no request)', r.text == 'OK' and member(carol, gid).endswith('1\t0') and member(dave, gid) == '', r)
        r = a.post_form('/myhabbo/groups/batch/confirm_give_rights', {'groupId': gid, 'targetIds': '%d,%d' % (bob, carol)})
        check('confirm give rights counts targets', 'selected 2 member' in r.text, r.text)
        r = a.post_form('/myhabbo/groups/batch/give_rights', {'groupId': gid, 'targetIds': bob})
        check('owner gives bob admin rights', r.text == 'OK' and member(bob, gid).startswith('2'), r)
        r = b.post_form('/myhabbo/groups/batch/give_rights', {'groupId': gid, 'targetIds': carol})
        check('admin can not give rights (owner only)', r.text == '' and member(carol, gid).startswith('1'), r)
        r = b.post_form('/myhabbo/groups/batch/remove', {'groupId': gid, 'targetIds': '%d,%d' % (alice, bob)})
        check('admin can not remove owner or himself', r.text == 'OK' and n("SELECT owner_id FROM groups_details WHERE id=%d" % gid) == alice
              and member(bob, gid).startswith('2'), r)
        r = c.post_form('/myhabbo/groups/batch/remove', {'groupId': gid, 'targetIds': bob})
        check('member can not remove admin', r.text == '' and member(bob, gid).startswith('2'), r)
        r = b.post_form('/myhabbo/groups/batch/remove', {'groupId': gid, 'targetIds': carol})
        check('admin removes member carol', r.text == 'OK' and member(carol, gid) == '', r)
        c.post_form('/groups/actions/join', {'groupId': gid})
        r = b.post_form('/myhabbo/groups/batch/decline', {'groupId': gid, 'targetIds': carol})
        check('admin declines carol\'s new request', r.text == 'OK' and member(carol, gid) == '', r)
        r = a.post_form('/myhabbo/groups/batch/decline', {'groupId': gid, 'targetIds': bob})
        check('decline does not remove real members', member(bob, gid).startswith('2'), r)
        r = a.post_form('/myhabbo/groups/batch/revoke_rights', {'groupId': bgid, 'targetIds': bob})
        check('IDOR: alice revoke rights in bob\'s group refused', r.text == '', r)
        r = a.post_form('/myhabbo/groups/batch/revoke_rights', {'groupId': gid, 'targetIds': bob})
        check('owner revokes bob\'s rights', r.text == 'OK' and member(bob, gid).startswith('1'), r)
        a.post_form('/groups/actions/update_group_settings', dict(base, type=2, roomId=alice_room))
        r = d.post_form('/groups/actions/join', {'groupId': gid})
        check('closed group: join refused', r.text == '' and member(dave, gid) == '', r)
        a.post_form('/groups/actions/update_group_settings', dict(base, type=0, roomId=alice_room))
        d.post_form('/groups/actions/join', {'groupId': gid})
        c.post_form('/groups/actions/join', {'groupId': gid})
        check('dave and carol join again', member(dave, gid).endswith('0') and member(carol, gid).endswith('0'))

        # ---- favourite group -> v14 client
        v14b = V14Client().connect(port=game.port)
        v14b.login_sso('tBob')
        v14b.recv_all()
        v14b.enter_flat(alice_room)
        v14b.recv_all()
        r = b.post_form('/groups/actions/confirm_select_favorite', {'groupId': gid})
        check('confirm select favourite (escaped name)', 'Alice  &lt;Group&gt;' in r.text or 'Alice &lt;Group&gt;' in r.text, r.text)
        r = b.get('/groups/actions/select_favorite?groupId=%d' % gid)
        check('GET select favourite refused', r.text == '' and n("SELECT favourite_group FROM users WHERE id=%d" % bob) == 0, r)
        r = b.post_form('/groups/actions/select_favorite', {'groupId': gid})
        check('bob selects favourite group', r.text == 'OK' and n("SELECT favourite_group FROM users WHERE id=%d" % bob) == gid, r)
        pk = v14b.recv_all(timeout=2.0)
        got = [badges(x) for h, x in pk if h == 309]
        check('v14: GROUP_BADGES (309) with the group badge after select_favorite', {gid: 'b0503Xs09114s05013s05015'} in got,
              [(h, readable(x)) for h, x in pk])
        check('v14: GROUP_MEMBERSHIP_UPDATE (310) sent', any(h == 310 for h, x in pk), [(h, readable(x)) for h, x in pk])
        r = a.post_form('/groups/actions/update_group_badge', {'groupId': gid, 'code': 'b0101Xs01'})
        check('owner changes badge -> redirect to group page', r.status == 302 and r.location.endswith('/groups/alicegroup') and
              q("SELECT badge FROM groups_details WHERE id=%d" % gid).split('\n')[-1] == 'b0101Xs01', r)
        time.sleep(1.0)
        v14b.recv_all(timeout=1.0)
        v14b.send(230)
        pk = v14b.recv_all(timeout=1.5)
        check('v14: GET_GROUP_BADGES shows new badge (RCON refreshgroup)', {gid: 'b0101Xs01'} in [badges(x) for h, x in pk if h == 309],
              [(h, readable(x)) for h, x in pk])
        b.post_form('/groups/actions/select_favorite', {'groupId': bgid})
        r = b.post_form('/groups/actions/deselect_favorite', {'groupId': gid})
        check('deselect of a group that is not the favourite keeps it', r.text == 'OK' and
              n("SELECT favourite_group FROM users WHERE id=%d" % bob) == bgid, r)
        b.post_form('/groups/actions/deselect_favorite', {'groupId': bgid})
        check('deselect favourite', n("SELECT favourite_group FROM users WHERE id=%d" % bob) == 0)
        c.post_form('/groups/actions/select_favorite', {'groupId': gid})
        r = c.post_form('/groups/actions/leave', {'groupId': gid})
        check('carol leaves: membership + favourite reset', 'location.href' in r.text and member(carol, gid) == '' and
              n("SELECT favourite_group FROM users WHERE id=%d" % carol) == 0, r.text)
        r = a.post_form('/groups/actions/leave', {'groupId': gid})
        check('owner can not leave', n("SELECT owner_id FROM groups_details WHERE id=%d" % gid) == alice, r)
        c.post_form('/groups/actions/join', {'groupId': gid})
        r = a.get('/me')
        check('/me lists my groups (escaped) + purchase button', 'purchase-group-button' in r.text and 'Alice  &lt;Group&gt;' not in r.text
              and 'Alice &lt;Group&gt;' in r.text and '/groups/alicegroup' in r.text, r.text[-4000:])
        r = b.get('/groups/alicegroup')
        check('member sees leave + favourite buttons with real group id', 'leave?groupId=%d' % gid in r.text and 'select-favorite-button' in r.text, r)

        # ---- forums: permissions
        r = g.get('/groups/alicegroup/discussions')
        check('guest: forum list', r.status == 200 and 'Please sign in to post new threads' in r.text, r)
        a.post_form('/groups/actions/update_group_settings', dict(base, roomId=alice_room, newTopicPermission=1))
        r = m.get('/groups/alicegroup/discussions')
        check('members-only threads: no New Thread for non-member', 'newtopic-upper' not in r.text, r)
        r = m.post_form('/discussions/actions/savetopic', {'groupId': gid, 'topicName': 'x', 'message': 'y', 'captcha': captcha(web, m)})
        check('non-member savetopic refused (members only)', 'rights to start a thread' in r.text and n("SELECT COUNT(*) FROM cms_forum_threads") == 0, r.text)
        a.post_form('/groups/actions/update_group_settings', dict(base, roomId=alice_room, newTopicPermission=2))
        r = b.post_form('/discussions/actions/savetopic', {'groupId': gid, 'topicName': 'x', 'message': 'y', 'captcha': captcha(web, b)})
        check('admins-only threads: member refused', 'rights to start a thread' in r.text and n("SELECT COUNT(*) FROM cms_forum_threads") == 0, r.text)
        a.post_form('/groups/actions/update_group_settings', dict(base, roomId=alice_room, newTopicPermission=0))
        r = g.post_form('/discussions/actions/savetopic', {'groupId': gid, 'topicName': 'x', 'message': 'y'})
        check('guest savetopic refused', r.text == '' and n("SELECT COUNT(*) FROM cms_forum_threads") == 0, r)
        r = b.get('/discussions/actions/savetopic?groupId=%d&topicName=x&message=y' % gid)
        check('GET savetopic refused', r.text == '' and n("SELECT COUNT(*) FROM cms_forum_threads") == 0, r)
        captcha(web, b)
        r = b.post_form('/discussions/actions/savetopic', {'groupId': gid, 'topicName': 'x', 'message': 'y', 'captcha': 'wrong'})
        check('wrong captcha -> captchaError', 'captchaError' in (r.headers.get('X-JSON') or '') and n("SELECT COUNT(*) FROM cms_forum_threads") == 0, r.headers)
        code = captcha(web, b)
        b.post_form('/discussions/actions/savetopic', {'groupId': gid, 'topicName': 'x', 'message': 'y', 'captcha': 'wrong'})
        r = b.post_form('/discussions/actions/savetopic', {'groupId': gid, 'topicName': 'x', 'message': 'y', 'captcha': code})
        check('captcha is single use', 'captchaError' in (r.headers.get('X-JSON') or '') and n("SELECT COUNT(*) FROM cms_forum_threads") == 0, r.headers)
        r = b.post_form('/discussions/actions/savetopic', {'groupId': gid, 'topicName': '   ', 'message': 'y', 'captcha': captcha(web, b)})
        check('empty title refused', 'valid message' in r.text and n("SELECT COUNT(*) FROM cms_forum_threads") == 0, r.text)
        msg = '<img src=x onerror=alert(1)>[b]bold[/b] [url=javascript:alert(1)]x[/url] darn &amp;'
        r = b.post_form('/discussions/actions/previewtopic', {'groupId': gid, 'topicName': '<script>t</script>', 'message': msg})
        check('preview topic escaped + BBCode', '&lt;img src=x' in r.text and '<b>bold</b>' in r.text and '&lt;script&gt;t' in r.text
              and 'href="javascript' not in r.text and '<img src=x' not in r.text and '&amp;amp;' in r.text, r.text.split('post-list-message-header')[1][:1500])
        r = b.post_form('/discussions/actions/savetopic', {'groupId': gid, 'topicName': '<script>t</script>' + 'z' * 40, 'message': msg,
                                                           'captcha': captcha(web, b)})
        tid = n("SELECT IFNULL(MAX(id), 0) FROM cms_forum_threads")
        check('bob starts a thread -> URL of the thread', tid > 0 and r.text.endswith('/groups/alicegroup/discussions/%d/id' % tid), r.text)
        check('title cut to 32, message stored as typed', q("SELECT topic_title FROM cms_forum_threads WHERE id=%d" % tid).split('\n')[-1]
              == ('<script>t</script>' + 'z' * 40)[:32] and q("SELECT message FROM cms_forum_replies WHERE thread_id=%d" % tid).split('\n')[-1] == msg)
        r = g.get('/groups/alicegroup/discussions/%d/id' % tid)
        check('guest reads thread: escaped, BBCode, wordfilter on read', r.status == 200 and '&lt;img src=x' in r.text and '<b>bold</b>' in r.text
              and '<img src=x' not in r.text and '&lt;script&gt;t' in r.text and '<script>t' not in r.text and 'bobba' in r.text
              and 'darn' not in r.text.split('id="group-postlist-list"')[1].split('new-post-entry-message')[0], r.text[-5000:])
        q("UPDATE users SET wordfilter_enabled=0 WHERE id=%d" % dave)
        r = d.get('/groups/alicegroup/discussions/%d/id' % tid)
        check('viewer with wordfilter off sees original', 'darn' in r.text, '')
        r = g.get('/groups/alicegroup/discussions')
        check('thread list shows thread (escaped)', 'discussions/%d/id' % tid in r.text and '&lt;script&gt;t' in r.text and '<script>t' not in r.text, r.text)

        # ---- replies
        r = d.post_form('/discussions/actions/savepost', {'groupId': gid, 'topicId': tid, 'message': 'dave reply', 'captcha': captcha(web, d)})
        check('member dave replies', 'dave reply' in r.text and n("SELECT COUNT(*) FROM cms_forum_replies WHERE thread_id=%d" % tid) == 2, r.text[-2000:])
        r = d.post_form('/discussions/actions/savepost', {'groupId': gid, 'topicId': tid, 'message': 'dave reply', 'captcha': captcha(web, d)})
        check('flood: same message twice refused', 'Do not spam' in r.text and n("SELECT COUNT(*) FROM cms_forum_replies WHERE thread_id=%d" % tid) == 2, r.text)
        r = m.post_form('/discussions/actions/savepost', {'groupId': gid, 'topicId': tid, 'message': 'mod reply', 'captcha': captcha(web, m)})
        check('non-member replies in public forum', n("SELECT COUNT(*) FROM cms_forum_replies WHERE thread_id=%d" % tid) == 3, r.text[-500:])
        r = b.post_form('/discussions/actions/savepost', {'groupId': bgid, 'topicId': tid, 'message': 'wrong group', 'captcha': captcha(web, b)})
        check('IDOR: thread with another group id refused', r.text == '' and n("SELECT COUNT(*) FROM cms_forum_replies WHERE thread_id=%d" % tid) == 3, r)
        for i in range(2):
            b.post_form('/discussions/actions/savepost', {'groupId': gid, 'topicId': tid, 'message': 'bob %d' % i, 'captcha': captcha(web, b)})
        r = g.get('/groups/alicegroup/discussions/%d/id/page/2' % tid)
        check('paging: page 2 of 2 (3 per page)', r.status == 200 and 'bob 0' in r.text and 'bob 1' in r.text and 'dave reply' not in r.text
              and 'discussions/%d/id/page/1' % tid in r.text, r.text[-3000:])
        r = g.get('/groups/alicegroup/discussions/%d/id/page/99' % tid)
        check('paging: page beyond the end shows the last page', 'bob 1' in r.text, '')

        # ---- read tracking + views
        views = n("SELECT views FROM cms_forum_threads WHERE id=%d" % tid)
        a.get('/groups/alicegroup/discussions/%d/id' % tid)
        a.get('/groups/alicegroup/discussions/%d/id' % tid)
        check('views counted once per session', n("SELECT views FROM cms_forum_threads WHERE id=%d" % tid) == views + 1)
        check('read replies stored for viewer (page 1 only)', n("SELECT COUNT(*) FROM cms_forums_read_replies WHERE user_id=%d" % alice) == 3)
        r = c.get('/groups/alicegroup/discussions')
        check('carol sees NEW marker', 'topiclist-row-topicnew' in r.text, '')

        # ---- private forum
        a.post_form('/groups/actions/update_group_settings', dict(base, roomId=alice_room, forumType=1))
        r = g.get('/groups/alicegroup/discussions/%d/id' % tid)
        check('private forum: guest denied, title not leaked', 'View forums denied' in r.text and 'zzzz' not in r.text and 'bob 0' not in r.text, r.text[-2000:])
        r = m.get('/groups/alicegroup/discussions')
        check('private forum: non-member thread list denied', 'View forums denied' in r.text and 'discussions/%d/id' % tid not in r.text, '')
        r = m.post_form('/discussions/actions/savepost', {'groupId': gid, 'topicId': tid, 'message': 'sneaky', 'captcha': captcha(web, m)})
        check('private forum: non-member reply refused', "can&#39;t reply" in r.text and 'sneaky' not in q("SELECT GROUP_CONCAT(message) FROM cms_forum_replies"), r.text)
        r = g.post_form('/discussions/actions/previewpost', {'groupId': gid, 'topicId': tid, 'message': 'x'})
        check('private forum: guest preview refused', r.text == '', r)
        r = d.get('/groups/alicegroup/discussions/%d/id' % tid)
        check('private forum: member reads', 'dave reply' in r.text, '')
        a.post_form('/groups/actions/update_group_settings', dict(base, roomId=alice_room, forumType=0))

        # ---- moderation
        first = n("SELECT MIN(id) FROM cms_forum_replies WHERE thread_id=%d" % tid)
        dave_reply = n("SELECT id FROM cms_forum_replies WHERE message='dave reply'")
        r = b.post_form('/discussions/actions/opentopicsettings', {'groupId': gid, 'topicId': tid})
        check('author (normal member) can not open thread settings', r.text == '', r)
        r = b.post_form('/discussions/actions/deletetopic', {'groupId': gid, 'topicId': tid})
        check('author can not delete thread', r.text == '' and n("SELECT COUNT(*) FROM cms_forum_threads WHERE id=%d" % tid) == 1, r)
        r = m.post_form('/discussions/actions/opentopicsettings', {'groupId': gid, 'topicId': tid})
        check('site staff can open thread settings', 'topic-settings-form' in r.text, r.text)
        r = a.post_form('/discussions/actions/savetopicsettings', {'groupId': gid, 'topicId': tid, 'topicName': 'Renamed <b>',
                                                                   'topicClosed': 1, 'topicSticky': 1, 'page': 1})
        check('owner closes, sticks and renames thread', q("SELECT topic_title, is_open, is_stickied FROM cms_forum_threads WHERE id=%d" % tid)
              .split('\n')[-1] == 'Renamed <b>\t0\t1' and 'Renamed &lt;b&gt;' in r.text, r.text[:500])
        r = d.post_form('/discussions/actions/savepost', {'groupId': gid, 'topicId': tid, 'message': 'closed?', 'captcha': captcha(web, d)})
        check('reply to closed thread refused', "can&#39;t reply" in r.text, r.text)
        r = d.post_form('/discussions/actions/updatepost', {'groupId': gid, 'topicId': tid, 'postId': dave_reply, 'message': 'edit',
                                                            'captcha': captcha(web, d)})
        check('edit in closed thread refused', r.text == '' and q("SELECT message FROM cms_forum_replies WHERE id=%d" % dave_reply)
              .split('\n')[-1] == 'dave reply', r)
        a.post_form('/discussions/actions/savetopicsettings', {'groupId': gid, 'topicId': tid, 'topicName': 'Renamed', 'topicClosed': 0,
                                                               'topicSticky': 0, 'page': 1})
        r = b.post_form('/discussions/actions/updatepost', {'groupId': gid, 'topicId': tid, 'postId': dave_reply, 'message': 'hijack',
                                                            'captcha': captcha(web, b)})
        check('editing someone else\'s post refused', r.text == '' and 'hijack' not in q("SELECT GROUP_CONCAT(message) FROM cms_forum_replies"), r)
        r = d.post_form('/discussions/actions/updatepost', {'groupId': gid, 'topicId': tid, 'postId': dave_reply, 'message': 'edited <u>',
                                                            'captcha': captcha(web, d), 'page': 1})
        check('author edits own post (marked edited, escaped)', q("SELECT message, is_edited FROM cms_forum_replies WHERE id=%d" % dave_reply)
              .split('\n')[-1] == 'edited <u>\t1' and 'edited &lt;u&gt;' in r.text and 'Last edited' in r.text, r.text[-3000:])
        r = d.post_form('/discussions/actions/deletepost', {'groupId': gid, 'topicId': tid, 'postId': first, 'page': 1})
        check('member can not delete someone else\'s post', r.text == '' and n("SELECT is_deleted FROM cms_forum_replies WHERE id=%d" % first) == 0, r)
        check('hidden input carries the text before the delete', 'edited &lt;u&gt;' in g.get('/groups/alicegroup/discussions/%d/id' % tid).text)
        r = d.post_form('/discussions/actions/deletepost', {'groupId': gid, 'topicId': tid, 'postId': dave_reply, 'page': 1})
        check('author hides own post', n("SELECT is_deleted FROM cms_forum_replies WHERE id=%d" % dave_reply) == 1 and '[Post deleted]' in r.text, r.text[-2000:])
        check('review finding: deleted text not in the AJAX render', 'edited &lt;u&gt;' not in r.text and 'edited <u>' not in r.text, r.text[-2000:])
        r = g.get('/groups/alicegroup/discussions/%d/id' % tid)
        check('review finding: deleted text not served to guests', r.status == 200 and 'edited &lt;u&gt;' not in r.text and '[Post deleted]' in r.text, r.text[-2000:])
        mod_reply = n("SELECT id FROM cms_forum_replies WHERE message='mod reply'")
        r = a.post_form('/discussions/actions/deletepost', {'groupId': gid, 'topicId': tid, 'postId': mod_reply, 'page': 1})
        check('owner deletes a post', n("SELECT COUNT(*) FROM cms_forum_replies WHERE id=%d" % mod_reply) == 0, r.text[-500:])
        r = a.post_form('/discussions/actions/deletepost', {'groupId': gid, 'topicId': tid, 'postId': first, 'page': 1})
        check('first post is only hidden', n("SELECT is_deleted FROM cms_forum_replies WHERE id=%d" % first) == 1, r.text[-500:])
        r = g.get('/groups/alicegroup/discussions/%d/id' % tid)
        check('review finding: moderator-hidden first post text not served', 'onerror=alert' not in r.text, r.text[-2000:])
        r = a.post_form('/discussions/actions/opentopicsettings', {'groupId': bgid, 'topicId': tid})
        check('IDOR: moderator of another group refused', r.text == '', r)

        # second thread of bob in bob's group: alice can not moderate it
        b.post_form('/discussions/actions/savetopic', {'groupId': bgid, 'topicName': 'Bob thread', 'message': 'hello', 'captcha': captcha(web, b)})
        btid = n("SELECT MAX(id) FROM cms_forum_threads")
        r = a.post_form('/discussions/actions/deletetopic', {'groupId': bgid, 'topicId': btid})
        check('IDOR: alice can not delete thread in bob\'s group', r.text == '' and n("SELECT COUNT(*) FROM cms_forum_threads WHERE id=%d" % btid) == 1, r)
        for i in range(2):
            b.post_form('/discussions/actions/savetopic', {'groupId': gid, 'topicName': 'T%d' % i, 'message': 'm%d' % i, 'captcha': captcha(web, b)})
        r = g.get('/groups/alicegroup/discussions/page/2')
        check('thread list paging (2 per page)', r.status == 200 and 'Renamed' in r.text, r.text[-2000:])

        # ---- group edit mode
        r = b.post_form('/groups/actions/startEditingSession/%d' % gid, {})
        check('normal member can not edit page', n("SELECT COUNT(*) FROM groups_edit_sessions") == 0, r)
        r = a.get('/groups/actions/startEditingSession/%d' % gid)
        check('GET start editing refused', n("SELECT COUNT(*) FROM groups_edit_sessions") == 0, r)
        q("INSERT INTO cms_stickers (user_id, sticker_id, is_placed) VALUES (%d, %d, 0)" % (alice, STICKER))
        sid = n("SELECT MAX(id) FROM cms_stickers")
        r = a.post_form('/groups/actions/startEditingSession/%d' % gid, {})
        check('owner starts editing', r.status == 302 and n("SELECT group_id FROM groups_edit_sessions WHERE user_id=%d" % alice) == gid, r)
        r = a.get('/groups/alicegroup')
        check('edit mode page', r.status == 200 and 'id="editmode"' in r.text and 'cancel-editing-form' in r.text, r)
        r = a.post_form('/myhabbo/sticker/place_sticker', {'selectedStickerId': sid, 'zindex': 5})
        check('place own sticker on group page', q("SELECT user_id, group_id, is_placed FROM cms_stickers WHERE id=%d" % sid)
              .split('\n')[-1] == '%d\t%d\t1' % (alice, gid) and 'sticker-%d' % sid in r.text, r.text)
        member_widget = n("SELECT s.id FROM cms_stickers s JOIN cms_stickers_catalogue c ON c.id=s.sticker_id WHERE s.group_id=%d AND c.data='memberwidget'" % gid)
        r = a.post_form('/myhabbo/widget/add', {'widgetId': member_widget, 'zindex': 6})
        check('place member widget', n("SELECT is_placed FROM cms_stickers WHERE id=%d" % member_widget) == 1 and 'MemberWidget' in r.text, r.text[:400])
        r = a.post_form('/groups/actions/saveEditingSession', {'stickers': '%d:100,200,7' % sid, 'widgets': '%d:300,400,8' % member_widget})
        check('save positions ends session', q("SELECT x, y, z FROM cms_stickers WHERE id=%d" % sid).split('\n')[-1] == '100\t200\t7' and
              n("SELECT COUNT(*) FROM groups_edit_sessions") == 0 and 'waitAndGo' in r.text, r.text)
        r = g.get('/groups/alicegroup')
        check('placed sticker + member widget visible', 'sticker-%d' % sid in r.text and 'MemberWidget' in r.text and 'avatar-list-%d-%d' % (member_widget, bob) in r.text, '')
        r = g.post_form('/myhabbo/avatarlist/membersearchpaging', {'widgetId': member_widget, 'pageNumber': 1, 'searchString': 'car'})
        check('member widget search', 'avatar-list-%d-%d' % (member_widget, carol) in r.text and 'avatar-list-%d-%d' % (member_widget, bob) not in r.text, r.text[:500])
        r = a.post_form('/myhabbo/sticker/place_sticker', {'selectedStickerId': sid})
        check('no edit session: placing refused', r.text == '', r)

        # ---- group guestbook
        gb = n("SELECT s.id FROM cms_stickers s JOIN cms_stickers_catalogue c ON c.id=s.sticker_id WHERE s.group_id=%d AND c.data='guestbookwidget'" % gid)
        r = d.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': '<b>hi</b> group'})
        entry = n("SELECT IFNULL(MAX(id), 0) FROM cms_guestbook_entries WHERE group_id=%d" % gid)
        check('member writes in group guestbook (escaped)', entry > 0 and '&lt;b&gt;hi' in r.text, r.text)
        r = c.post_form('/myhabbo/guestbook/remove', {'widgetId': gb, 'entryId': entry})
        check('other member can not delete entry', n("SELECT COUNT(*) FROM cms_guestbook_entries WHERE id=%d" % entry) == 1, r)
        r = a.post_form('/myhabbo/guestbook/remove', {'widgetId': gb, 'entryId': entry})
        check('group owner deletes entry', n("SELECT COUNT(*) FROM cms_guestbook_entries WHERE id=%d" % entry) == 0, r)
        d.post_form('/myhabbo/guestbook/add', {'widgetId': gb, 'message': 'second'})

        # ---- delete group
        b.post_form('/groups/actions/select_favorite', {'groupId': gid})
        v14b.recv_all(timeout=1.0)
        r = b.post_form('/groups/actions/delete_group', {'groupId': gid})
        check('non-owner can not delete group', r.text == '' and n("SELECT COUNT(*) FROM groups_details WHERE id=%d" % gid) == 1, r)
        r = a.get('/groups/actions/delete_group?groupId=%d' % gid)
        check('GET delete refused', n("SELECT COUNT(*) FROM groups_details WHERE id=%d" % gid) == 1, r)
        r = a.post_form('/groups/actions/confirm_delete_group', {'groupId': gid})
        check('confirm delete', 'Are you sure you want to delete the group' in r.text, r.text)
        r = a.post_form('/groups/actions/delete_group', {'groupId': gid})
        check('owner deletes group', 'deleted successfully' in r.text and n("SELECT COUNT(*) FROM groups_details WHERE id=%d" % gid) == 0, r.text)
        check('cleanup: memberships, threads, replies, read rows, guestbook, widgets',
              [n("SELECT COUNT(*) FROM groups_memberships WHERE group_id=%d" % gid),
               n("SELECT COUNT(*) FROM cms_forum_threads WHERE group_id=%d" % gid),
               n("SELECT COUNT(*) FROM cms_forum_replies WHERE thread_id=%d" % tid),
               n("SELECT COUNT(*) FROM cms_forums_read_replies"),
               n("SELECT COUNT(*) FROM cms_guestbook_entries WHERE group_id=%d" % gid),
               n("SELECT COUNT(*) FROM cms_stickers WHERE group_id=%d" % gid)] == [0, 0, 0, 0, 0, 0],
              q("SELECT * FROM cms_stickers WHERE group_id=%d" % gid))
        check('sticker returned to alice\'s inventory', q("SELECT user_id, group_id, is_placed FROM cms_stickers WHERE id=%d" % sid)
              .split('\n')[-1] == '%d\t0\t0' % alice)
        check('favourite + room link reset', n("SELECT favourite_group FROM users WHERE id=%d" % bob) == 0 and
              n("SELECT group_id FROM rooms WHERE id=%d" % alice_room) == 0)
        check('bob\'s thread in his own group untouched', n("SELECT COUNT(*) FROM cms_forum_threads WHERE id=%d" % btid) == 1)
        time.sleep(1.0)
        v14b.recv_all(timeout=1.0)
        v14b.send(230)
        pk = v14b.recv_all(timeout=1.5)
        check('v14: deleted favourite group no longer in GROUP_BADGES', all(gid not in badges(x) for h, x in pk if h == 309),
              [(h, readable(x)) for h, x in pk])
        check('deleted group page 404', g.get('/groups/alicegroup').status == 404)
        v14a.close()
        v14b.close()

        time.sleep(0.5)
        check('web error log empty', web.error_log() == '', web.error_log()[-3000:])
        check('game error log empty', game.error_log() == '', game.error_log()[-3000:])
        ok = not fails
finally:
    drop_db(DB)

print('\n%d failures: %s' % (len(fails), fails) if fails else '\nALL OK')
sys.exit(0 if ok else 1)
