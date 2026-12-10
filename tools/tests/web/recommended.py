#!/usr/bin/env python3
"""Kepler-Web recommendations + community page e2e: cms_recommended rooms (staff picks first, padded with the busiest
open flats; locked/password/hidden/staff-category rooms never listed, showname=0 hides the owner), top rated rooms and
hot groups tabs (/habblet/proxy, order cached by the Watchdog), recent topics (public forums only, wordfilter, XSS), random habbos (no banned or
hidden profiles, online status visibility; small hotel shuffled, big id span by random seeks, banned block not favouring the next user), user tag cloud, news box, /me Staff Picks + Recommended boxes."""
import html, os, re, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_rec'
fails = []


def check(name, cond, info=''):
    print('%-74s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else str(info)[:1500]))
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


def section(text, start, end):
    i = text.index(start)
    return text[i:text.index(end, i)]


def group(owner, name, forum_type=0, room=0):
    return int(q("INSERT INTO groups_details (name, description, owner_id, room_id, forum_type, alias) VALUES ('%s', '', %d, %d, %d, NULL); "
                 "SELECT LAST_INSERT_ID();" % (name, owner, room, forum_type)).split()[-1])


def topic(gid, uid, title):
    tid = int(q("INSERT INTO cms_forum_threads (group_id, poster_id, topic_title) VALUES (%d, %d, '%s'); SELECT LAST_INSERT_ID();"
                % (gid, uid, title)).split()[-1])
    q("INSERT INTO cms_forum_replies (thread_id, poster_id, message) VALUES (%d, %d, 'first')" % (tid, uid))
    return tid


create_db(DB)
q("DELETE FROM users")  # only the test users in "Random Habbos"
alice = create_web_user(DB, 'alice', 'secret123')
bob = create_web_user(DB, 'bob', 'secret123', wordfilter_enabled=0)
carol = create_web_user(DB, 'carol', 'secret123')
dave = create_web_user(DB, 'dave', 'secret123', profile_visible=0)
eve = create_web_user(DB, 'eve', 'secret123', is_online=1, online_status_visible=0, motto='<b>evil</b>')
fred = create_web_user(DB, 'fred', 'secret123', is_online=1)
q("INSERT INTO users_bans (ban_type, banned_value, message, banned_until) VALUES ('USER_ID', '%d', 'x', UNIX_TIMESTAMP() + 3600)" % carol)

r_busy = create_flat(DB, alice, name='Alice <b>busy</b>', visitors_now=10, visitors_max=25, rating=3)
q("UPDATE rooms SET description = 'desc <i>x</i>' WHERE id = %d" % r_busy)
r_quiet = create_flat(DB, alice, name='Alice quiet', visitors_now=0, visitors_max=0)
r_extra = create_flat(DB, fred, name='Extra flat', visitors_now=1)
r_locked = create_flat(DB, bob, name='Bob locked', accesstype=1, visitors_now=20, rating=9)
r_pass = create_flat(DB, bob, name='Bob password', accesstype=2, visitors_now=20, rating=9)
r_hidden = create_flat(DB, bob, name='Bob hidden', is_hidden=1, visitors_now=20, rating=9)
r_staff = create_flat(DB, bob, name='Bob staff HQ', visitors_now=20, rating=9)
q("UPDATE rooms SET category = 101 WHERE id = %d" % r_staff)
r_noname = create_flat(DB, bob, name='Bob anonymous', showname=0)
r_pick = create_flat(DB, fred, name='Fred staff pick')
q("INSERT INTO cms_recommended (recommended_id, type, is_staff_pick) VALUES (%d, 'ROOM', 0), (%d, 'ROOM', 1), (%d, 'ROOM', 0), "
  "(%d, 'ROOM', 0), (%d, 'ROOM', 0), (%d, 'ROOM', 0), (1, 'ROOM', 0), (999999, 'ROOM', 1)"
  % (r_noname, r_pick, r_locked, r_pass, r_hidden, r_staff))

g_rec = group(alice, 'Rec <script>x</script>', room=r_busy)
g_pick = group(bob, 'Picked group')
g_hot = group(fred, 'Hot group')
g_cold = group(fred, 'Cold group')
g_priv = group(alice, 'Private forum', forum_type=1)
q("INSERT INTO cms_recommended (recommended_id, type, is_staff_pick) VALUES (%d, 'GROUP', 0), (%d, 'GROUP', 1), (888888, 'GROUP', 0)"
  % (g_rec, g_pick))
q("INSERT INTO groups_memberships (user_id, group_id, is_pending) VALUES (%d, %d, 0), (%d, %d, 0), (%d, %d, 1), (%d, %d, 1), (%d, %d, 1)"
  % (alice, g_hot, bob, g_hot, alice, g_cold, bob, g_cold, eve, g_cold))
t_pub = topic(g_hot, fred, '<img src=x onerror=a()> darn')
t_priv = topic(g_priv, alice, 'Secret members topic')
q("INSERT INTO wordfilter (word) VALUES ('darn')")
q("INSERT INTO users_tags (user_id, tag) VALUES (%d, 'cool'), (%d, 'cool'), (%d, 'cool'), (%d, 'fun'), (%d, '<i>t</i>')"
  % (alice, bob, fred, alice, bob))
q("INSERT INTO users_tags (user_id, tag, room_id) VALUES (%d, 'roomtag', %d)" % (alice, r_busy))
q("INSERT INTO users_tags (user_id, tag, group_id) VALUES (%d, 'grouptag', %d)" % (alice, g_hot))

ok = False
try:
    with WebServer(DB) as web:
        g = WebClient(web.port)

        # ---- community page (guest)
        r = g.get('/community')
        t = r.text
        check('guest /community 200', r.status == 200, r)
        check('Community tab selected in header', '<strong>Community</strong>' in t)
        rec = section(t, 'id="rooms-habblet-list-container-h119"', 'room-toggle-more-data-h119"')
        names = re.findall(r'<span class="room-name">(.*?)</span>', rec)
        check('recommended rooms: staff pick first, then recommended, then busiest flats',
              names[:5] == ['Fred staff pick', 'Welcome Lounge', 'Bob anonymous', 'Alice &lt;b&gt;busy&lt;/b&gt;', 'Extra flat'], names)
        check('5 shown + rest in the hidden "more" list', len(names) == 6 and names[5] == 'Alice quiet'
              and rec.index('room-more-data-h119') < rec.index('Alice quiet'), names)
        for bad in ('Bob locked', 'Bob password', 'Bob hidden', 'Bob staff HQ'):
            check('not listed: ' + bad, bad not in t)
        check('room description escaped', 'desc &lt;i&gt;x&lt;/i&gt;' in rec and '<i>x</i>' not in t)
        busy = section(rec, 'roomid="%d"' % r_busy, '</li>')
        check('owner link by id + occupancy 40% -> level 3', 'href="%s/home/%d/id">alice</a>' % ('http://localhost:8080', alice) in busy
              or '/home/%d/id">alice</a>' % alice in busy, busy)
        check('occupancy class', 'room-occupancy-3' in rec and 'room-occupancy-0' in rec, rec)
        check('showname=0 room has no owner', 'room-owner' not in section(rec, 'roomid="%d"' % r_noname, '</li>'))
        check('public room has no owner', 'room-owner' not in section(rec, 'roomid="1"', '</li>'))
        check('enter link opens the client', 'onclick="HabboClient.openOrFocus(this); return false;">Enter' in rec)

        topics = section(t, 'class="active-discussions-toplist"', 'discussions-toggle-more-data-h121')
        check('recent topic from public forum listed, escaped + filtered for guests',
              '&lt;img src=x onerror=a()&gt; bobba' in topics and '<img src=x' not in t, topics)
        check('topic link', '/groups/%d/id/discussions/%d/id' % (g_hot, t_pub) in topics)
        check('private forum topic not listed', 'Secret members topic' not in t)

        habbos = section(t, 'id="homes-habblet-list-container"', '<map')
        check('random habbos: alice, bob, eve, fred', all('>%s</div>' % x in habbos for x in ('alice', 'bob', 'eve', 'fred')), habbos)
        check('banned carol not listed', '>carol<' not in habbos)
        check('dave (profile_visible=0) not listed', '>dave<' not in habbos)
        check('fred online, eve hides status', 'class="active-name online">fred<' in habbos and 'class="active-name offline">eve<' in habbos)
        check('motto escaped', '&lt;b&gt;evil&lt;/b&gt;' in habbos and '<b>evil' not in habbos)
        check('home url by id', '/home/%d/id"' % eve in habbos)

        tags = section(t, 'class="tag-list"', '</ul>')
        check('tag cloud: user tags sorted with sizes', re.findall(r'href="[^"]*/tag/[^"]*" class="tag" style="font-size: (\d+)px;">(.*?)</a>', tags) ==
              [('10', '&lt;i&gt;t&lt;/i&gt;'), ('20', 'cool'), ('10', 'fun')], tags)
        check('room/group tags not in the cloud', 'roomtag' not in t and 'grouptag' not in t)
        check('no news placeholder', 'There is no news.' in t)

        # ---- ajax tabs
        r = g.get('/habblet/proxy?hid=h120')
        names = re.findall(r'<span class="room-name">(.*?)</span>', r.text)
        check('top rated tab: only rated open flats', r.status == 200 and names == ['Alice &lt;b&gt;busy&lt;/b&gt;'], r.text)
        r = g.get('/habblet/proxy?hid=h122')
        hot = re.findall(r'<span class="index">(\d+)\.</span> (.*?)</a>', r.text)
        check('hot groups: most new members first, pending not counted', r.status == 200 and hot[0] == ('1', 'Hot group')
              and [h[1] for h in hot].index('Hot group') < len(hot), hot)
        check('hot groups names escaped', 'Rec &lt;script&gt;x&lt;/script&gt;' in r.text and '<script>x' not in r.text, r.text)
        check('hot groups: cold group (only pending) after hot', [h[1] for h in hot].index('Cold group') > 0, hot)
        for bad in ('/habblet/proxy?hid=nope', '/habblet/proxy', "/habblet/proxy?hid=h120'%20OR%201=1"):
            r = g.get(bad)
            check('unknown hid -> empty 200: ' + bad, r.status == 200 and r.text == '', r)

        q("UPDATE groups_details SET name = 'Hot renamed' WHERE id = %d" % g_hot)
        hot = re.findall(r'<span class="index">(\d+)\.</span> (.*?)</a>', g.get('/habblet/proxy?hid=h122').text)
        check('hot groups: order cached, names read fresh (rename shows at once)', hot[0] == ('1', 'Hot renamed'), hot)

        # ---- random habbos on a big id span: random seeks on the primary key instead of ORDER BY RAND()
        many = {}
        for k in range(1, 31):
            name = ('hid%d' if k % 5 == 0 else 'ban%d' if k % 5 == 1 else 'vis%d') % k
            q("INSERT INTO users (id, username, password, figure, motto, sex, birthday, email, profile_visible) VALUES "
              "(%d, '%s', 'x', '1000118001270012900121001', '', 'M', '01.01.2000', '%s@x', %d)" % (k * 10000, name, name, k % 5 != 0))
            if k % 5 == 1:
                q("INSERT INTO users_bans (ban_type, banned_value, message, banned_until) VALUES ('USER_ID', '%d', 'x', UNIX_TIMESTAMP() + 3600)" % (k * 10000))
            many[name] = k
        for i in range(3):
            listed = re.findall(r'class="active-name (?:online|offline)">(.*?)<', section(g.get('/community').text, 'id="homes-habblet-list-container"', '<map'))
            check('big hotel random habbos #%d: 10-18 distinct, only visible + not banned' % i, 10 <= len(listed) <= 18
                  and len(set(listed)) == len(listed) and all(x.startswith('vis') or x in ('alice', 'bob', 'eve', 'fred') for x in listed), listed)
        q("DELETE FROM users WHERE id >= 10000; DELETE FROM users_bans WHERE banned_value LIKE '%0000'")

        # ---- dense big hotel with a block of 3000 banned ids (spam wave) followed by 3000 visible users: seeks
        # landing in the block must neither pick the first user after it on every page nor scan the block
        base = n("SELECT MAX(id) FROM users") + 10
        q("INSERT INTO users (id, username, password, figure, motto, sex, birthday, email, profile_visible) SELECT %d + seq, "
          "CONCAT(IF(seq <= 3000, 'blk', 'den'), seq), 'x', '1000118001270012900121001', '', 'M', '01.01.2000', CONCAT('d', seq, '@x'), 1 "
          "FROM seq_1_to_6000; INSERT INTO users_bans (ban_type, banned_value, message, banned_until) "
          "SELECT 'USER_ID', %d + seq, 'x', UNIX_TIMESTAMP() + 3600 FROM seq_1_to_3000" % (base, base))
        first_after = 'den3001'
        pages = []
        for i in range(6):
            t0 = time.time()
            text = g.get('/community').text
            took = time.time() - t0
            pages.append(re.findall(r'class="active-name (?:online|offline)">(.*?)<', section(text, 'id="homes-habblet-list-container"', '<map')))
            check('banned block #%d: 18 distinct, none banned, fast (%.2fs)' % (i, took), len(set(pages[-1])) == 18
                  and not any(x.startswith('blk') for x in pages[-1]) and took < 2, pages[-1])
        check('banned block: first user after the block not on every page', sum(first_after in p for p in pages) < len(pages),
              [first_after in p for p in pages])
        q("DELETE FROM users WHERE id > %d; DELETE FROM users_bans WHERE CAST(banned_value AS UNSIGNED) > %d" % (base, base))

        # ---- logged in
        b = login(web, 'bob')
        r = b.get('/community')
        check('bob (wordfilter off) sees the original word', r.status == 200 and 'onerror=a()&gt; darn' in r.text)
        check('logged-in header still has Community tab selected', '<strong>Community</strong>' in r.text)
        r = b.get('/me')
        t = r.text
        check('/me 200', r.status == 200, r)
        picks = section(t, '<h2>Staff Picks</h2>', 'Rounder.init')
        check('/me staff pick room (no dead row)', 'Fred staff pick' in picks and 'Bob anonymous' not in picks, picks)
        check('/me staff pick group', '>Picked group</a>' in picks and '/groups/%d/id' % g_pick in picks, picks)
        recbox = section(t, '<h2 class="title">Recommended</h2>', 'Rounder.init')
        check('/me recommended group escaped, with room link', 'Rec &lt;script&gt;x&lt;/script&gt;' in recbox
              and 'class="group-room"' in recbox and '<script>x' not in t, recbox)
        check('/me recommended box only has recommended groups', 'Picked group' not in recbox)
        check('/me news box still rendered (include)', 'There is no news.' in t)
        check('Community tab link on /me', 'href="http://localhost:8080/community">Community</a>' in t or '/community">Community</a>' in t)

        q("DELETE FROM cms_recommended")
        r = b.get('/me')
        check('/me without recommendations: no empty boxes', r.status == 200 and 'Staff Picks' not in r.text
              and '<h2 class="title">Recommended</h2>' not in r.text)
        r = g.get('/community')
        names = re.findall(r'<span class="room-name">(.*?)</span>', r.text)
        check('empty cms_recommended: busiest open flats (upstream behaviour)', names[:1] == ['Alice &lt;b&gt;busy&lt;/b&gt;']
              and 'Welcome Lounge' not in names and 'Fred staff pick' in names, names)

        # empty DB tables
        q("DELETE FROM rooms WHERE owner_id > 0; DELETE FROM cms_forum_threads; DELETE FROM cms_forum_replies; DELETE FROM users_tags; DELETE FROM groups_details")
        r = g.get('/community')
        check('empty lists render placeholders', r.status == 200 and 'There are no open rooms right now.' in r.text
              and 'There are no discussions yet.' in r.text and 'No tags to display.' in r.text, r.text[-3000:])
        r = g.get('/habblet/proxy?hid=h122')
        check('hot groups empty placeholder', 'There are no groups yet.' in r.text)
        r = g.get('/habblet/proxy?hid=h120')
        check('top rated empty placeholder', 'No rooms have been rated yet.' in r.text)

        # news page links back to community
        r = g.get('/articles')
        check('/articles sub-navigation links to /community', '/community">Community</a>' in r.text)

        time.sleep(0.5)
        check('web error log empty', web.error_log() == '', web.error_log()[-3000:])
        check('no ERROR/exception in web stdout', 'ERROR' not in web.log() and 'Exception' not in web.log(), web.log()[-3000:])
        ok = not fails
finally:
    drop_db(DB)

print('\n%d failures: %s' % (len(fails), fails) if fails else '\nALL OK')
sys.exit(0 if ok else 1)
