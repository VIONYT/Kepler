#!/usr/bin/env python3
"""Kepler-Web "site" area e2e: account settings (/profile tabs: preferences live in the hotel via RCON refresh_settings,
motto + RCON refresh_looks, email, password, trade), friend management (delete both directions + RCON remove_friend, IDOR), friend requests from "Search Habbos"
(+ RCON friend_request), quickmenu, credits (web voucher redeem + RCON refresh_credits, history), Habbo Club purchase
(+ RCON refresh_club), collectables, games/highscores, FAQ, tags + tag fight; guests, GET on POST endpoints, bans."""
import os, re, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_site'
fails = []


def check(name, cond, info=''):
    print('%-78s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else str(info)[:1500]))
    if not cond:
        fails.append(name)


def q(s):
    return sql(DB, s).strip()


def n(s):
    return int(q(s).split()[-1])


def val(s):
    return q(s).split('\n')[-1].strip()


def login(web, name, password='secret123'):
    w = WebClient(web.port)
    r = w.post_form('/account/submit', {'username': name, 'password': password})
    assert r.status == 302 and r.location == '/me', r
    return w


XRW = {'X-Requested-With': 'XMLHttpRequest'}

create_db(DB)
alice = create_web_user(DB, 'alice', 'secret123', credits=100)
bob = create_web_user(DB, 'bob', 'secret123')
carol = create_web_user(DB, 'carol<i>', 'secret123')
dave = create_web_user(DB, 'dave', 'secret123', profile_visible=0)
eve = create_web_user(DB, 'eve', 'secret123')
frank = create_web_user(DB, 'frank', 'secret123', allow_friend_requests=0)
gina = create_web_user(DB, 'gina', 'secret123')
q("UPDATE users SET email = CONCAT(username, '@example.com')")
q("UPDATE users SET created_at = NOW() - INTERVAL 10 DAY WHERE id <> %d" % alice)
q("INSERT INTO users_bans (ban_type, banned_value, message, banned_until) VALUES ('USER_ID', '%d', 'x', UNIX_TIMESTAMP() + 3600)" % eve)
# alice <-> bob (both rows), carol -> alice (one row), bob <-> dave
q("INSERT INTO messenger_friends (from_id, to_id) VALUES (%d, %d), (%d, %d), (%d, %d), (%d, %d), (%d, %d)"
  % (alice, bob, bob, alice, carol, alice, bob, dave, dave, bob))
q("UPDATE users SET battleball_points = 50 WHERE id = %d; UPDATE users SET battleball_points = 80 WHERE id = %d; "
  "UPDATE users SET battleball_points = 999 WHERE id = %d; UPDATE users SET snowstorm_points = 7 WHERE id = %d" % (alice, bob, eve, gina))
q("INSERT INTO users_tags (user_id, tag) VALUES (%d, 'cool'), (%d, 'cool'), (%d, 'cool'), (%d, 'cool'), (%d, 'fun'), (%d, '<script>x</script>')"
  % (alice, bob, dave, eve, gina, bob))
room = create_flat(DB, alice, name='Alice <i>room</i>')
gid = int(q("INSERT INTO groups_details (name, description, owner_id, room_id, forum_type, alias) VALUES ('Tag <b>group</b>', '', %d, 0, 0, NULL); "
            "SELECT LAST_INSERT_ID();" % bob).split()[-1])
q("INSERT INTO groups_memberships (user_id, group_id, is_pending) VALUES (%d, %d, 0)" % (alice, gid))
q("INSERT INTO users_tags (user_id, tag, group_id) VALUES (%d, 'cool', %d)" % (bob, gid))
# vouchers
sale_code = val("SELECT sale_code FROM catalogue_items WHERE sale_code <> '' LIMIT 1")
q("INSERT INTO vouchers (voucher_code, credits, is_single_use, allow_new_users) VALUES ('CRED10', 10, 1, 1), ('MULTI5', 5, 0, 1), "
  "('FURNI', 3, 1, 1), ('OLDONLY', 7, 1, 0)")
q("INSERT INTO vouchers_items (voucher_code, catalogue_sale_code) VALUES ('FURNI', '%s')" % sale_code)
# collectable: a visible catalogue item, rotation with a second (non-existing) sprite
coll_page, coll_sprite, coll_name = q("SELECT SUBSTRING_INDEX(ci.page_id, ',', 1), d.sprite, ci.name FROM catalogue_items ci JOIN items_definitions d "
                                      "ON d.id = ci.definition_id WHERE ci.is_hidden = 0 AND ci.name <> '' AND ci.page_id <> '' AND d.sprite <> '' "
                                      "ORDER BY ci.id LIMIT 1").split('\n')[-1].split('\t')
q("INSERT INTO catalogue_collectables (store_page, admin_page, expiry, lifetime, current_position, class_names) "
  "VALUES (9999, %s, UNIX_TIMESTAMP() + 86400, 86400, 0, '%s,nosuchsprite')" % (coll_page, coll_sprite))

q("INSERT INTO settings (setting, value) VALUES ('max.connections.per.ip', '10') ON DUPLICATE KEY UPDATE value = '10'")
ok = False
try:
    with Server(DB) as game, WebServer(DB, rcon_port=game.rcon_port) as web:
        g = WebClient(web.port)

        # ---- guests
        for path in ('/credits', '/credits/collectables', '/games', '/help', '/help/anything', '/tag', '/tag/cool',
                     '/tag/search?tag=cool', '/club', '/credits/club', '/habblet/personalhighscores?gameId=1'):
            r = g.get(path)
            check('guest GET %s 200' % path, r.status == 200, r)
        for path in ('/profile', '/credits/history'):
            r = g.get(path)
            check('guest GET %s redirected' % path, r.status == 302, r)
        for path in ('/quickmenu/friends_all', '/quickmenu/groups', '/quickmenu/rooms', '/friendmanagement/ajax/viewcategory'):
            r = g.get(path)
            check('guest %s empty' % path, r.status == 200 and r.text.strip() == '', r)
        for path, fields in (('/profile/profileupdate', {'motto': 'guest'}), ('/habblet/ajax/updatemotto', {'motto': 'guest'}),
                             ('/habblet/ajax/redeemvoucher', {'voucherCode': 'CRED10'}), ('/habboclub/habboclub_subscribe', {'optionNumber': '1'}),
                             ('/habblet/ajax/addFriend', {'accountId': str(alice)}), ('/friendmanagement/ajax/deletefriends', {'friendId': str(alice)})):
            r = g.post_form(path, fields)
            check('guest POST %s refused' % path, r.status in (200, 302) and 'success' not in r.text.lower(), r)
        check('guest posts changed nothing', n("SELECT COUNT(*) FROM vouchers WHERE voucher_code='CRED10'") == 1
              and n("SELECT COUNT(*) FROM messenger_friends") == 5 and val("SELECT motto FROM users WHERE id=%d" % alice) != 'guest')
        r = g.get('/tag')
        check('header has Coins + Games tabs, footer FAQ link', '/credits"' in r.text and '/games"' in r.text and '/help"' in r.text)

        # ---- game clients: alice, bob, gina online
        ca = V14Client().connect(port=game.port); ca.login_sso('t-alice'); ca.recv_all(timeout=1)
        cb = V14Client().connect(port=game.port); cb.login_sso('t-bob'); cb.recv_all(timeout=1)
        cg = V14Client().connect(port=game.port); cg.login_sso('t-gina'); cg.recv_all(timeout=1)
        for c in (ca, cb, cg):  # MESSENGER_INIT: loads the console friend lists
            c.send(12); c.recv_all(timeout=1)

        a = login(web, 'alice')
        for path in ('/me', '/profile', '/profile?tab=3', '/profile?tab=4', '/profile?tab=5', '/profile?tab=6', '/profile?tab=99',
                     '/credits', '/credits/history', '/credits/history?period=2020-01', '/credits/history?period=junk', '/club',
                     '/credits/club', '/credits/collectables', '/games', '/help', '/tag', '/tag/cool', '/tag/search?tag=fun'):
            r = a.get(path)
            check('alice GET %s 200' % path, r.status == 200 and 'Exception' not in r.text, r)
        r = a.get('/me')
        check('/me motto editor + me navi + search habblet', 'motto' in r.text and '/profile"' in r.text and 'HabboSearchHabblet' in r.text)

        # ---- preferences + motto (RCON refresh_settings for the cached preferences, refresh_looks -> USER_OBJECT 5)
        def follow_code(expected):  # bob follows alice until the expected FOLLOW_ERROR (349) code (RCON is asynchronous)
            code, end = None, time.time() + 5
            while time.time() < end:
                cb.send(262, body(alice))
                b_ = cb.wait_for(349, timeout=1)
                code = Reader(b_).int() if b_ else None
                if code == expected:
                    break
                time.sleep(0.2)
            return code

        def console_online(c, uid):  # FRIENDLIST_UPDATE (15) -> FRIENDS_UPDATE (13): online flag of uid, None if not listed
            c.send(15)
            d, res = c.wait_for(13, timeout=3), None
            if d is not None:
                rd = Reader(d)
                for _ in range(rd.int()):
                    i, _m, on, _l = rd.int(), rd.string(), rd.bool(), rd.string()
                    res = on if i == uid else res
            return res

        ca.enter_flat(room); ca.recv_all(timeout=1)
        cb.send(15); cb.recv_all(timeout=0.5)
        r = a.get('/profile/profileupdate')
        check('GET profileupdate -> redirect', r.status == 302)
        r = a.post_form('/profile/profileupdate', {'motto': '<b>hi</b> there', 'visibility': 'NOBODY', 'showOnlineStatus': 'false',
                                                     'wordFilterSetting': 'false', 'followFriendSetting': 'false'})
        check('profileupdate ok', r.status == 200 and 'Account settings updated successfully.' in r.text, r)
        row = q("SELECT motto, profile_visible, online_status_visible, wordfilter_enabled, allow_friend_requests, allow_stalking FROM users WHERE id=%d" % alice).split('\n')[-1].split('\t')
        check('preferences saved', row == ['<b>hi</b> there', '0', '0', '0', '0', '0'], row)
        check('motto escaped on the settings page', '&lt;b&gt;hi&lt;/b&gt; there' in r.text and '<b>hi</b>' not in r.text)
        body_ = ca.wait_for(5, timeout=5)
        check('RCON refresh_looks -> USER_OBJECT with new motto', body_ is not None and b'<b>hi</b> there' in body_, body_)
        # live without relog (RCON refresh_settings): hidden, no follow, no friend requests, no wordfilter
        check('live: hidden alice -> follow says offline (1)', follow_code(1) == 1)
        check('live: hidden alice -> offline in bob\'s console', console_online(cb, alice) is False)
        cg.send(39, string('alice'))
        check('live: allow_friend_requests=0 -> in-game request refused (260)', cg.wait_for(260, timeout=3) is not None
              and n("SELECT COUNT(*) FROM messenger_requests") == 0)
        cb.send(33, body(1, alice, 'shit happens'))
        body_ = ca.wait_for(134, timeout=3)
        check('live: wordfilter_enabled=0 -> console message unfiltered', body_ is not None and b'shit happens' in body_, body_)
        a.post_form('/profile/profileupdate', {'motto': '<b>hi</b> there', 'visibility': 'NOBODY', 'showOnlineStatus': 'true',
                                               'wordFilterSetting': 'false', 'followFriendSetting': 'false'})
        check('live: visible again, allow_stalking=0 -> follow refused (3)', follow_code(3) == 3)
        check('live: visible alice -> online in bob\'s console', console_online(cb, alice) is True)
        r = a.post_form('/profile/profileupdate', {'motto': '<b>hi</b> there', 'visibility': 'EVERYONE', 'showOnlineStatus': 'true',
                                                     'wordFilterSetting': 'true', 'allowFriendRequests': 'true', 'followFriendSetting': 'true'})
        row = q("SELECT profile_visible, online_status_visible, wordfilter_enabled, allow_friend_requests, allow_stalking FROM users WHERE id=%d" % alice).split('\n')[-1].split('\t')
        check('preferences back on', row == ['1', '1', '1', '1', '1'], row)
        got, end = None, time.time() + 5
        while got is None and time.time() < end:  # refused (260) until refresh_settings arrived
            cg.send(39, string('alice'))
            got = ca.wait_for(132, timeout=1)
        check('live: allow_friend_requests=1 -> in-game request reaches alice', got is not None and b'gina' in got
              and n("SELECT COUNT(*) FROM messenger_requests WHERE from_id=%d AND to_id=%d" % (gina, alice)) == 1, got)
        ca.send(38, body(False, 1, gina))
        for _ in range(50):
            if n("SELECT COUNT(*) FROM messenger_requests") == 0:
                break
            time.sleep(0.1)
        check('alice declined gina', n("SELECT COUNT(*) FROM messenger_requests") == 0)
        cg.recv_all(timeout=0.5)
        cb.send(262, body(alice))
        body_ = cb.wait_for(286, timeout=3)
        check('live: allow_stalking=1 -> follow forwards bob (ROOMFORWARD 286)', body_ is not None)
        cb.send(33, body(1, alice, 'shit happens'))
        body_ = ca.wait_for(134, timeout=3)
        check('live: wordfilter_enabled=1 -> console message filtered', body_ is not None and b'bobba happens' in body_, body_)
        # race: settings saved while a password login (TRY_LOGIN, slow Argon2) is running; refresh_settings arrives
        # before addPlayer and is dropped, the login must re-read the row afterwards
        dw = login(web, 'dave')
        stale = []
        for i in range(4):
            q("UPDATE users SET online_status_visible = 1 WHERE id = %d" % dave)
            cd = V14Client().connect(port=game.port)
            cd.recv_all(1.0); cd.send(206); cd.recv_all(1.0); cd.send(202); cd.recv_all(1.0)
            cd.send(4, string('dave') + string('secret123'))
            dw.post_form('/profile/profileupdate', {'motto': '', 'visibility': 'NOBODY', 'showOnlineStatus': 'false',
                                                    'wordFilterSetting': 'true', 'allowFriendRequests': 'true', 'followFriendSetting': 'true'})
            logged_in = cd.wait_for(3, timeout=5) is not None
            time.sleep(1)
            cb.recv_all(timeout=0.2)
            cb.send(262, body(dave))
            b_ = cb.wait_for(349, timeout=3)
            code = Reader(b_).int() if b_ else None
            if not logged_in or code != 1 or val("SELECT online_status_visible FROM users WHERE id=%d" % dave) != '0':
                stale.append((i, logged_in, code))
            cd.close()
            for _ in range(50):
                if val("SELECT is_online FROM users WHERE id=%d" % dave) == '0':
                    break
                time.sleep(0.1)
        check('race: settings saved during TRY_LOGIN -> hidden for the session (follow 1)', not stale, stale)

        r = a.post_form('/habblet/ajax/updatemotto', {'motto': 'x' * 40 + '\x02'})
        check('updatemotto cut to 32 chars', r.status == 200 and r.text == 'x' * 32 and val("SELECT motto FROM users WHERE id=%d" % alice) == 'x' * 32, r)
        body_ = ca.wait_for(5, timeout=5)
        check('updatemotto -> USER_OBJECT', body_ is not None and b'x' * 32 in body_)
        r = a.post_form('/habblet/ajax/updatemotto', {'motto': '<img src=x>'})
        check('updatemotto returns escaped motto', r.text == '&lt;img src=x&gt;', r)
        r = a.get('/habblet/ajax/updatemotto?motto=hacked')
        check('GET updatemotto changes nothing', val("SELECT motto FROM users WHERE id=%d" % alice) == '<img src=x>')

        # ---- email
        r = a.post_form('/profile/emailupdate', {'password': 'wrong', 'email': 'new@example.com'})
        check('email: wrong password refused', 'Your current password is invalid' in r.text and val("SELECT email FROM users WHERE id=%d" % alice) == 'alice@example.com', r)
        r = a.post_form('/profile/emailupdate', {'password': 'secret123', 'email': 'BOB@example.com'})
        check('email: duplicate refused', 'already used' in r.text and val("SELECT email FROM users WHERE id=%d" % alice) == 'alice@example.com', r)
        r = a.post_form('/profile/emailupdate', {'password': 'secret123', 'email': 'not-an-email<script>'})
        check('email: invalid refused', 'The email you entered is invalid' in r.text and '<script>' not in r.text)
        r = a.post_form('/profile/emailupdate', {'password': 'secret123', 'email': 'alice2@example.com'})
        check('email changed', 'changed successfully' in r.text and val("SELECT email FROM users WHERE id=%d" % alice) == 'alice2@example.com', r)

        # ---- password
        r = a.post_form('/profile/passwordupdate', {'currentpassword': 'nope', 'newpassword': 'newpass456', 'newpasswordconfirm': 'newpass456'})
        check('password: wrong current refused', 'Your current password is invalid' in r.text, r)
        r = a.post_form('/profile/passwordupdate', {'currentpassword': 'secret123', 'newpassword': 'newpass456', 'newpasswordconfirm': 'other456'})
        check('password: mismatch refused', r.status == 200 and 'changed successfully' not in r.text, r)
        old_hash = val("SELECT password FROM users WHERE id=%d" % alice)
        a_other = login(web, 'alice')  # site review finding: other sessions must end with the password change
        check('second session logged in', a_other.get('/profile').status == 200)
        sid = a.cookie('HTTPSESSID')
        r = a.post_form('/profile/passwordupdate', {'currentpassword': 'secret123', 'newpassword': 'newpass456', 'newpasswordconfirm': 'newpass456'})
        new_hash = val("SELECT password FROM users WHERE id=%d" % alice)
        check('password changed (argon2), session rotated', 'changed successfully' in r.text and new_hash != old_hash
              and new_hash.startswith('$argon2') and a.cookie('HTTPSESSID') != sid, (r, new_hash[:12]))
        check('still logged in after rotation', a.get('/profile').status == 200)
        r = a_other.get('/me')
        check('pw change: other session logged out (/me redirects)', r.status == 302, r)
        r = a_other.post_form('/profile/profileupdate', {'motto': 'stolen session'})
        check('pw change: other session cannot change the motto', val("SELECT motto FROM users WHERE id=%d" % alice) != 'stolen session'
              and 'updated successfully' not in r.text, r)
        check('pw change: current session still logged in', a.get('/me').status == 200)
        r = WebClient(web.port).post_form('/account/submit', {'username': 'alice', 'password': 'secret123'})
        check('old password no longer works', r.location != '/me', r)
        a = login(web, 'alice', 'newpass456')

        # ---- trade
        r = a.post_form('/profile/securitysettingupdate', {'password': 'bad'})
        check('trade: wrong password refused', 'Your current password is invalid' in r.text and val("SELECT trade_enabled FROM users WHERE id=%d" % alice) == '1')
        r = a.post_form('/profile/securitysettingupdate', {'password': 'newpass456'})
        check('trade off', 'trade settings have been saved' in r.text and val("SELECT trade_enabled FROM users WHERE id=%d" % alice) == '0', r)
        r = a.post_form('/profile/securitysettingupdate', {'password': 'newpass456', 'tradingsetting': 'true'})
        check('trade on', val("SELECT trade_enabled FROM users WHERE id=%d" % alice) == '1')
        q("UPDATE users SET trade_ban_expiration = UNIX_TIMESTAMP() + 86400 WHERE id = %d" % alice)
        check('trade ban shown', 'You are banned from trading until' in a.get('/profile?tab=6').text)

        # ---- friend management
        r = a.get('/profile?tab=5')
        check('friends tab lists bob + carol (escaped)', '>bob</td>' in r.text and 'carol&lt;i&gt;' in r.text and 'carol<i>' not in r.text
              and '>dave<' not in r.text, r.text[-2000:])
        r = a.get('/friendmanagement/ajax/viewcategory?searchString=car&pageSize=50')
        check('friend search', 'carol&lt;i&gt;' in r.text and '>bob<' not in r.text, r.text)
        r = a.get('/friendmanagement/ajax/viewcategory?searchString=%25')
        check('friend search: % is literal', 'carol' not in r.text and '>bob<' not in r.text, r.text)
        r = a.get('/friendmanagement/ajax/deletefriends?friendId=%d' % bob)
        check('GET deletefriends deletes nothing', n("SELECT COUNT(*) FROM messenger_friends") == 5)
        r = a.post_form('/friendmanagement/ajax/deletefriends', {'friendId': str(dave)}, headers=XRW)
        check('IDOR: deleting a non-friend (bob<->dave) does nothing', n("SELECT COUNT(*) FROM messenger_friends WHERE %d IN (from_id, to_id)" % dave) == 2)
        cb.recv_all(timeout=0.5)
        r = a.post_form('/friendmanagement/ajax/deletefriends', [('friendList[]', str(bob)), ('friendList[]', 'junk')], headers=XRW)
        check('delete bob: fragment without bob', r.status == 200 and '>bob<' not in r.text and 'carol&lt;i&gt;' in r.text, r.text)
        check('both rows alice<->bob deleted', n("SELECT COUNT(*) FROM messenger_friends WHERE (from_id=%d AND to_id=%d) OR (from_id=%d AND to_id=%d)"
                                                % (alice, bob, bob, alice)) == 0)
        body_ = cb.wait_for(138, timeout=5)
        check('RCON remove_friend -> REMOVE_FRIEND (138) to online bob', body_ is not None, body_)
        r = a.post_form('/friendmanagement/ajax/deletefriends', {'friendId': str(carol)})
        check('plain form delete -> redirect to tab 5', r.status == 302 and r.location.endswith('/profile?tab=5'), r)
        check('carol (one-direction row) deleted', n("SELECT COUNT(*) FROM messenger_friends WHERE %d IN (from_id, to_id)" % carol) == 0)

        # ---- friend requests + habbo search
        r = a.get('/habblet/habbosearchcontent?searchString=gi')
        check('habbo search finds gina', '>gina<' in r.text or 'gina' in r.text, r.text)
        r = a.get('/habblet/habbosearchcontent?searchString=g')
        check('habbo search needs 2 chars', 'gina' not in r.text)
        r = a.get('/habblet/habbosearchcontent?searchString=%25%25')
        check('habbo search: % literal', 'gina' not in r.text and 'bob' not in r.text)
        r = a.post_form('/habblet/ajax/confirmAddFriend', {'accountId': str(carol)})
        check('confirmAddFriend escapes the name', 'carol&lt;i&gt;' in r.text and 'carol<i>' not in r.text, r.text)
        r = a.get('/habblet/ajax/addFriend?accountId=%d' % gina)
        check('GET addFriend does nothing', n("SELECT COUNT(*) FROM messenger_requests") == 0)
        r = a.post_form('/habblet/ajax/addFriend', {'accountId': str(gina)})
        check('friend request sent', 'Friend request has been sent successfully.' in r.text
              and n("SELECT COUNT(*) FROM messenger_requests WHERE from_id=%d AND to_id=%d" % (alice, gina)) == 1, r.text)
        body_ = cg.wait_for(132, timeout=5)
        check('RCON friend_request -> FRIEND_REQUEST (132) to online gina', body_ is not None and b'alice' in body_, body_)
        r = a.post_form('/habblet/ajax/addFriend', {'accountId': str(gina)})
        check('duplicate request refused', 'already a friend request' in r.text and n("SELECT COUNT(*) FROM messenger_requests") == 1)
        # site review finding: after an in-game decline a new web request must reach the online console again
        cg.send(38, body(False, 1, alice))
        for _ in range(50):
            if n("SELECT COUNT(*) FROM messenger_requests") == 0:
                break
            time.sleep(0.1)
        check('gina declined in-game', n("SELECT COUNT(*) FROM messenger_requests") == 0)
        r = a.post_form('/habblet/ajax/addFriend', {'accountId': str(gina)})
        body_ = cg.wait_for(132, timeout=5)
        check('re-request after decline -> FRIEND_REQUEST (132) again', 'sent successfully' in r.text and body_ is not None and b'alice' in body_, (r.text, body_))
        r = a.post_form('/habblet/ajax/addFriend', {'accountId': str(frank)})
        check('frank does not accept requests', 'does not accept friend requests' in r.text)
        for target in (alice, 999999):
            r = a.post_form('/habblet/ajax/addFriend', {'accountId': str(target)})
            check('request to self/unknown refused (%d)' % target, 'error finding the user' in r.text)
        check('only one request stored', n("SELECT COUNT(*) FROM messenger_requests") == 1)

        # ---- quickmenu
        q("INSERT INTO messenger_friends (from_id, to_id) VALUES (%d, %d)" % (alice, gina))
        r = a.get('/quickmenu/friends_all')
        check('quickmenu friends: gina', '>gina</a>' in r.text and 'bob' not in r.text, r.text)
        r = a.get('/quickmenu/rooms')
        check('quickmenu rooms escaped', 'Alice &lt;i&gt;room&lt;/i&gt;' in r.text and '<i>room' not in r.text, r.text)
        r = a.get('/quickmenu/groups')
        check('quickmenu groups escaped', 'Tag &lt;b&gt;group&lt;/b&gt;' in r.text and '<b>group' not in r.text, r.text)

        # ---- vouchers
        ca.recv_all(timeout=0.5)
        r = a.post_form('/habblet/ajax/redeemvoucher', {'voucherCode': 'CRED10'})
        check('voucher redeemed', 'you received 10 coins' in r.text and n("SELECT credits FROM users WHERE id=%d" % alice) == 110, r.text)
        check('single-use voucher deleted + history + transaction', n("SELECT COUNT(*) FROM vouchers WHERE voucher_code='CRED10'") == 0
              and n("SELECT COUNT(*) FROM vouchers_history WHERE voucher_code='CRED10' AND user_id=%d" % alice) == 1
              and n("SELECT COUNT(*) FROM users_transactions WHERE user_id=%d AND description LIKE 'Voucher CRED10%%'" % alice) == 1)
        body_ = ca.wait_for(6, timeout=5)
        check('RCON refresh_credits -> CREDIT_BALANCE 110', body_ is not None and body_.startswith(b'110'), body_)
        r = a.post_form('/habblet/ajax/redeemvoucher', {'voucherCode': 'CRED10'})
        check('single-use voucher twice -> error', 'could not be found' in r.text and n("SELECT credits FROM users WHERE id=%d" % alice) == 110)
        r = a.post_form('/credits', {'voucherCode': 'MULTI5'})
        check('non-JS purse form redeems', r.status == 200 and 'you received 5 coins' in r.text and n("SELECT credits FROM users WHERE id=%d" % alice) == 115, r)
        r = a.post_form('/habblet/ajax/redeemvoucher', {'voucherCode': 'MULTI5'})
        check('multi-use voucher once per user', 'could not be found' in r.text and n("SELECT credits FROM users WHERE id=%d" % alice) == 115
              and n("SELECT COUNT(*) FROM vouchers WHERE voucher_code='MULTI5'") == 1)
        r = a.post_form('/habblet/ajax/redeemvoucher', {'voucherCode': 'FURNI'})
        check('furni voucher refused, not consumed', 'redeem it in the purse in the hotel' in r.text
              and n("SELECT COUNT(*) FROM vouchers WHERE voucher_code='FURNI'") == 1 and n("SELECT credits FROM users WHERE id=%d" % alice) == 115, r.text)
        r = a.post_form('/habblet/ajax/redeemvoucher', {'voucherCode': 'OLDONLY'})
        check('new account refused, voucher kept', 'account is too new' in r.text and n("SELECT COUNT(*) FROM vouchers WHERE voucher_code='OLDONLY'") == 1, r.text)
        b = login(web, 'bob')
        r = b.post_form('/habblet/ajax/redeemvoucher', {'voucherCode': 'OLDONLY'})
        check('old account may redeem it', 'you received 7 coins' in r.text, r.text)
        for code in ('', "x' OR '1'='1", 'A' * 300):
            r = a.post_form('/habblet/ajax/redeemvoucher', {'voucherCode': code})
            check('bad code -> error (%s)' % code[:12], 'could not be found' in r.text)
        r = a.get('/credits/history')
        check('history lists voucher transactions', 'Voucher CRED10 redeemed for 10 credits' in r.text, r.text[-3000:])
        r = b.get('/credits/history')
        check('history only shows own transactions', 'CRED10' not in r.text)

        # ---- Habbo Club
        # homes review finding: no web purchases while in the hotel (the game server caches credits and club)
        q("UPDATE users SET credits = 100 WHERE id = %d" % alice)
        r = a.post_form('/habboclub/habboclub_subscribe', {'optionNumber': '1'})
        check('HC: refused while in the hotel', 'leave the hotel' in r.text and n("SELECT credits FROM users WHERE id=%d" % alice) == 100
              and n("SELECT club_expiration FROM users WHERE id=%d" % alice) == 0, r.text)
        ca.close()
        for _ in range(50):
            if n("SELECT is_online FROM users WHERE id=%d" % alice) == 0:
                break
            time.sleep(0.1)
        q("UPDATE users SET credits = 20 WHERE id = %d" % alice)
        r = a.post_form('/habboclub/habboclub_subscribe', {'optionNumber': '1'})
        check('HC: not enough credits', "enough credits to complete" in r.text and n("SELECT club_expiration FROM users WHERE id=%d" % alice) == 0
              and n("SELECT credits FROM users WHERE id=%d" % alice) == 20, r.text)
        r = a.get('/habboclub/habboclub_subscribe?optionNumber=1')
        check('HC: GET does nothing', n("SELECT credits FROM users WHERE id=%d" % alice) == 20)
        r = a.post_form('/habboclub/habboclub_subscribe', {'optionNumber': '9'})
        check('HC: invalid option does nothing', r.text.strip() == '' and n("SELECT credits FROM users WHERE id=%d" % alice) == 20)
        q("UPDATE users SET credits = 100 WHERE id = %d" % alice)
        now = int(time.time())
        r = a.post_form('/habboclub/habboclub_subscribe', {'optionNumber': '1'})
        exp = n("SELECT club_expiration FROM users WHERE id=%d" % alice)
        check('HC bought: 25 credits, 31 days', 'successfully subscribed' in r.text and n("SELECT credits FROM users WHERE id=%d" % alice) == 75
              and abs(exp - (now + 31 * 86400)) < 30, (r.text, exp - now))
        r = a.post_form('/habboclub/habboclub_subscribe', {'optionNumber': '2'})
        exp2 = n("SELECT club_expiration FROM users WHERE id=%d" % alice)
        check('HC extended from the old expiration (+93 days, 60 credits)', exp2 - exp == 93 * 86400 and n("SELECT credits FROM users WHERE id=%d" % alice) == 15, exp2 - exp)
        # site review finding: first web HC (club_subscribed still 0) must not give the 12-month HC2 badge
        q("UPDATE users SET sso_ticket = 't-alice2' WHERE id = %d" % alice)
        ca = V14Client().connect(port=game.port); pk = ca.login_sso('t-alice2')
        pk += ca.recv_all(timeout=2)
        badges = [b for h, b in pk if h == 229]
        check('web HC: login shows HC1 but not HC2', n("SELECT club_subscribed FROM users WHERE id=%d" % alice) == 0 and badges
              and b'HC1' in badges[-1] and b'HC2' not in badges[-1], badges)
        check('web HC: no HC2 row', n("SELECT COUNT(*) FROM users_badges WHERE user_id=%d AND badge='HC2'" % alice) == 0)
        ca.close()
        check('HC transactions logged', n("SELECT COUNT(*) FROM users_transactions WHERE user_id=%d AND description LIKE 'Habbo Club%%'" % alice) == 2)
        r = a.post_form('/habboclub/habboclub_confirm', {'optionNumber': '3'})
        check('HC confirm dialog', r.status == 200 and '105' in r.text, r.text)
        r = a.get('/club')
        check('/club shows days left', r.status == 200, r)

        # ---- collectables, highscores, tags
        r = g.get('/credits/collectables')
        check('collectable shown with name', r.status == 200 and coll_name.replace('&', '&amp;').replace('<', '&lt;') in r.text, (coll_name, r.text[-3000:]))
        r = g.get('/habblet/personalhighscores?gameId=1')
        names = re.findall(r'class="scores-name"><a [^>]*>(.*?)</a>', r.text)
        check('battleball highscores without banned eve', names == ['bob', 'alice'], names)
        r = g.get('/habblet/personalhighscores?gameId=2')
        names = re.findall(r'class="scores-name"><a [^>]*>(.*?)</a>', r.text)
        check('snowstorm highscores', names == ['gina'], names)
        r = g.get('/habblet/personalhighscores?gameId=3')
        check('unknown game -> battleball', re.findall(r'class="scores-name"><a [^>]*>(.*?)</a>', r.text) == ['bob', 'alice'])
        r = g.get('/tag/cool')
        check('tag search: alice, bob + group; not banned eve / hidden dave', '/home/%d/id' % alice in r.text and '/home/%d/id' % bob in r.text
              and '/home/%d/id' % eve not in r.text and '/home/%d/id' % dave not in r.text and 'Tag &lt;b&gt;group&lt;/b&gt;' in r.text, r.text[-3000:])
        r = g.get('/tag/search?tag=FUN')
        check('tag search form (lowercased)', '/home/%d/id' % gina in r.text and '1 result(s) for "fun"' in r.text, r.text[-3000:])
        r = g.get('/tag/%3Cscript%3Ex%3C%2Fscript%3E')
        check('XSS tag escaped', r.status == 200 and '<script>x</script>' not in r.text and '&lt;script&gt;x&lt;/script&gt;' in r.text)
        r = g.get('/tag/%E0%A4%A')
        check('bad url encoding -> no 500', r.status in (200, 400, 404), r)
        r = g.post_form('/habblet/ajax/tagfight', {'tag1': 'cool', 'tag2': 'fun'})
        check('tag fight', r.status == 200 and 'The winner is:' in r.text, r.text)
        r = g.post_form('/habblet/ajax/tagfight', {'tag1': '<b>a</b>', 'tag2': '<b>a</b>'})
        check('tag fight tie escaped', 'Tie!' in r.text and '<b>a</b>' not in r.text, r.text)

        # ---- banned user
        q("INSERT INTO users_bans (ban_type, banned_value, message, banned_until) VALUES ('USER_ID', '%d', 'banned now', UNIX_TIMESTAMP() + 3600)" % alice)
        r = a.post_form('/habblet/ajax/updatemotto', {'motto': 'banned motto'})
        check('banned: updatemotto refused', val("SELECT motto FROM users WHERE id=%d" % alice) != 'banned motto' and r.text == '', r)
        r = a.post_form('/profile/profileupdate', {'motto': 'banned motto'})
        check('banned: profileupdate refused', val("SELECT motto FROM users WHERE id=%d" % alice) != 'banned motto' and 'updated successfully' not in r.text)
        r = a.get('/quickmenu/friends_all')
        check('banned: quickmenu empty', r.text.strip() == '')
        r = a.post_form('/habblet/ajax/redeemvoucher', {'voucherCode': 'FURNI'})
        check('banned: voucher refused', 'redeem' not in r.text.lower() or 'could not' in r.text)

        for c in (ca, cb, cg):
            c.close()
        time.sleep(1)
        check('web error log empty', web.error_log() == '', web.error_log()[-3000:])
        check('game error log empty', game.error_log() == '', game.error_log()[-3000:])
    ok = not fails
finally:
    drop_db(DB)
print('\n%s (%d failures) %s' % ('PASS' if ok else 'FAIL', len(fails), fails))
sys.exit(0 if ok else 1)
