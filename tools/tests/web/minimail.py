#!/usr/bin/env python3
"""Kepler-Web minimail e2e: compose/reply/inbox/sent/trash/conversation, ownership (IDOR), friend rule, XSS,
limits, wordfilter, pagination, unread feed on /me."""
import html, json, os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_minimail'
fails = []


def check(name, cond, info=''):
    print('%-66s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else str(info)[:700]))
    if not cond:
        fails.append(name)


def q(s):
    return sql(DB, s).strip()


def xjson(r):
    v = r.headers.get('X-JSON')
    return json.loads(v) if v else {}


def login(web, name):
    w = WebClient(web.port)
    r = w.post_form('/account/submit', {'username': name, 'password': 'secret123'})
    assert r.status == 302 and r.location == '/me', r
    return w


def rows(where):
    return int(q("SELECT COUNT(*) FROM cms_minimail WHERE " + where).split()[-1])


create_db(DB)
alice = create_web_user(DB, 'alice', 'secret123')
bob = create_web_user(DB, 'bob', 'secret123')
carol = create_web_user(DB, 'carol', 'secret123')
dave = create_web_user(DB, 'dave', 'secret123')
# friendships in both orientations of our messenger_friends model (one row per pair)
q("INSERT INTO messenger_friends (from_id, to_id) VALUES (%d, %d), (%d, %d)" % (bob, alice, alice, dave))
q("UPDATE users SET wordfilter_enabled = 1 WHERE id = %d" % bob)
q("UPDATE users SET wordfilter_enabled = 0 WHERE id = %d" % alice)
q("INSERT INTO wordfilter (word) VALUES ('darn')")

try:
    with WebServer(DB) as web:
        g = WebClient(web.port)
        r = g.post_form('/minimail/sendMessage', {'recipientIds': str(bob), 'subject': 's', 'body': 'b'})
        check('guest send: empty response', r.status == 200 and r.text == '', r)
        r = g.post_form('/minimail/loadMessages', {'label': 'inbox'})
        check('guest list: empty response', r.text == '', r)
        check('guest: nothing stored', rows('1') == 0)

        a = login(web, 'alice')
        r = a.get('/me')
        check('/me 200 with minimail box', r.status == 200 and 'id="mail"' in r.text and 'My Messages' in r.text, r)
        check('/me empty inbox', 'No messages' in r.text and 'friendCount: 2,' in r.text, r.text[-4000:])

        r = a.get('/minimail/recipients')
        rec = json.loads(r.text.split('\n', 1)[1].rsplit('*/', 1)[0])
        check('recipients = friends (both row directions)', sorted(x['id'] for x in rec) == sorted([bob, dave]), r.text)
        check('recipients have names', {x['name'] for x in rec} == {'bob', 'dave'}, rec)

        r = a.get('/minimail/sendMessage?recipientIds=%d&subject=x&body=y' % bob)
        check('GET sendMessage refused', r.text == '' and rows('1') == 0, r)

        subj = '<script>alert(1)</script> darn & co'
        body = '[b]hi[/b] <img src=x onerror=alert(1)> [url=javascript:alert(1)]x[/url] darn &amp; raw'
        r = a.post_form('/minimail/sendMessage', {'recipientIds': '%d,%d,abc,%d' % (bob, bob, carol), 'subject': subj, 'body': body})
        check('send to friend: success message', xjson(r).get('message') == 'Message sent successfully.', r.headers)
        check('send: two copies for bob only (dup id once, carol not friend)', rows('to_id=%d' % bob) == 2 and rows('to_id=%d' % carol) == 0)
        check('stored text unchanged (raw, unfiltered)', q("SELECT COUNT(*) FROM cms_minimail WHERE message = '%s'" % body.replace("'", "''")).split()[-1] == '2')
        bob_copy = int(q("SELECT id FROM cms_minimail WHERE target_id=%d" % bob).split()[-1])
        alice_copy = int(q("SELECT id FROM cms_minimail WHERE target_id=%d AND to_id=%d" % (alice, bob)).split()[-1])

        r = a.post_form('/minimail/sendMessage', {'recipientIds': str(carol), 'subject': 's', 'body': 'b'})
        check('send to non-friend refused', 'could not be sent' in xjson(r).get('message', '') and rows('to_id=%d' % carol) == 0, r.headers)
        r = a.post_form('/minimail/sendMessage', {'recipientIds': str(alice), 'subject': 's', 'body': 'b'})
        check('send to self refused', rows('to_id=%d' % alice) == 0)
        r = a.post_form('/minimail/sendMessage', {'recipientIds': str(bob), 'subject': 'x' * 101, 'body': 'b'})
        check('subject > 100 refused', xjson(r).get('message') == 'The subject is too long.' and rows('1') == 2, r.headers)
        r = a.post_form('/minimail/sendMessage', {'recipientIds': str(bob), 'subject': 's', 'body': 'x' * 4097})
        check('body > 4096 refused', xjson(r).get('message') == 'Your message is too long.' and rows('1') == 2, r.headers)
        r = a.post_form('/minimail/sendMessage', {'recipientIds': ','.join(str(i) for i in range(1000, 1051)), 'subject': 's', 'body': 'b'})
        check('> 50 recipients refused', 'at most' in xjson(r).get('message', '') and rows('1') == 2, r.headers)

        r = a.post_form('/minimail/loadMessages', {'label': 'sent', 'start': '0'})
        t = r.text
        check('sent folder lists message to bob', 'To: bob' in t and xjson(r).get('totalMessages') == 1, t)
        check('sent: subject escaped', '<script>alert(1)</script>' not in t and '&lt;script&gt;alert(1)&lt;/script&gt;' in t, t)
        check('alice (filter off) sees original word', 'darn' in t and 'bobba' not in t, t)
        r = a.post_form('/minimail/loadMessages', {'label': 'inbox'})
        check('alice inbox empty', xjson(r).get('totalMessages') == 0 and 'No messages' in r.text, r.text)

        # IDOR: alice must not reach bob's copy
        r = a.get('/minimail/loadMessage?messageId=%d' % bob_copy)
        check('IDOR: alice cannot read bob\'s copy', r.text == '', r.text)
        r = a.post_form('/minimail/deleteMessage', {'messageId': bob_copy})
        check('IDOR: alice cannot trash bob\'s copy', r.text == '' and rows('id=%d AND is_trash=0' % bob_copy) == 1, r)
        r = a.post_form('/minimail/sendMessage', {'messageId': bob_copy, 'body': 'hijack'})
        check('IDOR: alice cannot reply via bob\'s copy', rows("message='hijack'") == 0, r.headers)
        check('IDOR: bob still unread', rows('id=%d AND is_read=0' % bob_copy) == 1)

        b = login(web, 'bob')
        r = b.get('/me')
        check('/me unread feed for bob', '1 unread message</a>' in r.text, r.text[:6000])
        check('/me inbox lists alice message', 'msg-%d' % bob_copy in r.text and '>alice<' in r.text, r.text)
        check('/me escaped subject + filtered for bob', '&lt;script&gt;' in r.text and 'bobba &amp; co' in r.text and '<script>alert' not in r.text)
        r = b.post_form('/minimail/loadMessages', {'label': 'inbox', 'unreadOnly': 'true'})
        check('unreadOnly lists the unread message', xjson(r).get('totalMessages') == 1, r.headers)

        r = b.get('/minimail/loadMessage?messageId=%d' % bob_copy)
        check('GET loadMessage shows message but does not mark read', '<b>hi</b>' in r.text and rows('id=%d AND is_read=0' % bob_copy) == 1, r.text)
        r = b.post_form('/minimail/loadMessage', {'messageId': bob_copy})
        t = r.text
        check('loadMessage: BBCode rendered', '<b>hi</b>' in t, t)
        check('loadMessage: html escaped, no javascript link', '<img src=x' not in t and '&lt;img src=x' in t and 'href="javascript' not in t, t)
        check('loadMessage: wordfilter for bob, &amp; kept as typed', 'bobba' in t and 'darn' not in t and '&amp;amp; raw' in t, t)
        check('loadMessage: From/To', '<b>From:</b> alice' in t and '<b>To:</b> bob' in t, t)
        check('POST loadMessage marks read', rows('id=%d AND is_read=1' % bob_copy) == 1)
        check('alice copy not marked read', rows('id=%d AND is_read=0' % alice_copy) == 1)
        r = b.get('/me')
        check('/me unread feed gone', 'unread message' not in r.text)

        r = b.post_form('/minimail/preview', {'body': '[b]x[/b]<script>y</script>'})
        check('preview BBCode + escaped', r.text == '<b>x</b>&lt;script&gt;y&lt;/script&gt;', r.text)
        r = g.post_form('/minimail/preview', {'body': '[b]x[/b]'})
        check('guest preview empty', r.text == '', r.text)

        # reply from the inbox
        r = b.post_form('/minimail/sendMessage', {'messageId': bob_copy, 'body': 'thanks [i]alice[/i]'})
        check('reply sent', xjson(r).get('message') == 'Message sent successfully.', r.headers)
        check('reply in alice inbox with Re: and conversation', rows("target_id=%d AND to_id=%d AND subject LIKE 'Re: %%' AND conversation_id=%d" % (alice, alice, bob_copy)) == 1)
        check('original copy joined the conversation', rows('id=%d AND conversation_id=%d' % (bob_copy, bob_copy)) == 1)
        check('twin root copy (alice) joined the conversation', rows('id=%d AND conversation_id=%d' % (alice_copy, bob_copy)) == 1)
        reply_alice = int(q("SELECT id FROM cms_minimail WHERE target_id=%d AND to_id=%d" % (alice, alice)).split()[-1])
        # alice replies to the reply -> same conversation, no "Re: Re:"
        r = a.post_form('/minimail/sendMessage', {'messageId': reply_alice, 'body': 'again'})
        check('reply to reply: same conversation, single Re:', rows("to_id=%d AND message='again' AND conversation_id=%d AND subject NOT LIKE 'Re: Re:%%'" % (bob, bob_copy)) == 2)
        r = b.post_form('/minimail/loadMessages', {'label': 'conversation', 'conversationId': bob_copy})
        check('conversation view (bob): original + replies', xjson(r).get('totalMessages') == 3 and 'You are reading a conversation' in r.text, r.text)
        r = a.post_form('/minimail/loadMessages', {'label': 'conversation', 'conversationId': bob_copy})
        check('conversation view (alice): her root + replies, own copies only', xjson(r).get('totalMessages') == 3 and 'msg-%d' % alice_copy in r.text and 'msg-%d' % bob_copy not in r.text, r.text)
        r = a.post_form('/minimail/loadMessage', {'messageId': alice_copy})
        check('alice root copy has conversation link', 'rel-%d' % bob_copy in r.text, r.text)
        r = a.post_form('/minimail/sendMessage', {'messageId': alice_copy, 'body': 'from sent'})
        check('reply from Sent to root reuses conversation', rows("message='from sent' AND conversation_id=%d" % bob_copy) == 2)
        check('no second conversation started', rows('conversation_id=%d' % alice_copy) == 0)
        r = b.post_form('/minimail/loadMessages', {'label': 'conversation', 'conversationId': bob_copy})
        check('conversation view (bob) after 3 replies', xjson(r).get('totalMessages') == 4, r.headers)

        # trash / undelete / delete / empty trash
        r = b.post_form('/minimail/deleteMessage', {'messageId': bob_copy})
        check('delete -> trash', 'moved to the trash' in xjson(r).get('message', '') and rows('id=%d AND is_trash=1' % bob_copy) == 1, r.headers)
        r = b.post_form('/minimail/loadMessages', {'label': 'trash'})
        check('trash folder lists it', 'msg-%d' % bob_copy in r.text and 'empty-trash' in r.text, r.text)
        r = b.get('/minimail/undeleteMessage?messageId=%d' % bob_copy)
        check('GET undelete refused', r.text == '' and rows('id=%d AND is_trash=1' % bob_copy) == 1)
        r = b.post_form('/minimail/undeleteMessage', {'messageId': bob_copy})
        check('undelete', rows('id=%d AND is_trash=0' % bob_copy) == 1 and xjson(r).get('message') == 'Message undeleted.', r.headers)
        b.post_form('/minimail/deleteMessage', {'messageId': bob_copy})
        r = b.post_form('/minimail/deleteMessage', {'messageId': bob_copy})
        check('delete in trash -> deleted for good', rows('id=%d AND is_deleted=1' % bob_copy) == 1, r.headers)
        r = b.get('/minimail/loadMessage?messageId=%d' % bob_copy)
        check('deleted message unreadable', r.text == '')
        check('alice copy untouched by bob deleting', rows('id=%d AND is_trash=0 AND is_deleted=0' % alice_copy) == 1)
        r = a.post_form('/minimail/emptyTrash', {})
        check('alice empty trash does not touch bob', rows('target_id=%d AND is_deleted=0' % bob) >= 1)
        b.post_form('/minimail/deleteMessage', {'messageId': int(q("SELECT id FROM cms_minimail WHERE target_id=%d AND message='again'" % bob).split()[-1])})
        r = b.post_form('/minimail/emptyTrash', {})
        check('bob empty trash', 'emptied' in xjson(r).get('message', '') and rows('target_id=%d AND is_trash=1 AND is_deleted=0' % bob) == 0, r.headers)

        # friend removed -> reply no longer possible
        q("DELETE FROM messenger_friends WHERE from_id=%d AND to_id=%d" % (bob, alice))
        r = a.post_form('/minimail/sendMessage', {'messageId': reply_alice, 'body': 'not a friend'})
        check('reply to ex-friend refused', rows("message='not a friend'") == 0 and 'could not be sent' in xjson(r).get('message', ''), r.headers)

        # pagination: 13 messages alice -> dave
        for i in range(13):
            a.post_form('/minimail/sendMessage', {'recipientIds': str(dave), 'subject': 'p%d' % i, 'body': 'b'})
        d = login(web, 'dave')
        r = d.post_form('/minimail/loadMessages', {'label': 'inbox', 'start': '0'})
        check('page 1: 10 items, older link', r.text.count('class="message-item') == 10 and 'class="older"' in r.text and '1 - 10 of 13' in r.text, r.text)
        check('page 1: newest first', r.text.index('p12') < r.text.index('p11'), '')
        r = d.post_form('/minimail/loadMessages', {'label': 'inbox', 'start': '10'})
        check('page 2: 3 items, newer link', r.text.count('class="message-item') == 3 and 'class="newer"' in r.text and '11 - 13 of 13' in r.text, r.text)
        r = d.post_form('/minimail/loadMessages', {'label': '../evil', 'start': '-5'})
        check('bad label/start fall back to inbox page 1', '1 - 10 of 13' in r.text, r.text)
        r = d.get('/me')
        check('/me 13 unread', '13 unread messages</a>' in r.text)

        # flood limit: 100 sent copies per hour (deleted ones count too)
        q("INSERT INTO cms_minimail (target_id, sender_id, to_id, subject, message, is_deleted, date_sent) "
          "SELECT %d, %d, %d, 'f', 'f', 1, NOW() FROM seq_1_to_200 LIMIT %d" % (alice, alice, dave, 99 - rows('target_id=%d AND sender_id=%d' % (alice, alice))))
        q("INSERT INTO cms_minimail (target_id, sender_id, to_id, subject, message, date_sent) VALUES (%d, %d, %d, 'old', 'old', NOW() - INTERVAL 2 HOUR)" % (alice, alice, dave))
        r = a.post_form('/minimail/sendMessage', {'recipientIds': '%d,%d' % (dave, carol), 'subject': 's', 'body': 'over quota'})
        check('flood: 2 recipients with 1 left refused', 'too many' in xjson(r).get('message', '') and rows("message='over quota'") == 0, r.headers)
        r = a.post_form('/minimail/sendMessage', {'recipientIds': str(dave), 'subject': 's', 'body': 'last one'})
        check('flood: last message within quota sent', rows("message='last one'") == 2, r.headers)
        r = a.post_form('/minimail/sendMessage', {'recipientIds': str(dave), 'subject': 's', 'body': 'flood'})
        check('flood: 101st refused', 'too many' in xjson(r).get('message', '') and rows("message='flood'") == 0, r.headers)
        r = d.post_form('/minimail/sendMessage', {'recipientIds': str(alice), 'subject': 's', 'body': 'dave ok'})
        check('flood limit is per user', rows("message='dave ok'") == 2, r.headers)

        # banned user: no access
        q("INSERT INTO users_bans (ban_type, banned_value, message, banned_until) VALUES ('USER_ID', '%d', 'x', UNIX_TIMESTAMP() + 3600)" % dave)
        r = d.post_form('/minimail/loadMessages', {'label': 'inbox'})
        check('banned user (live session): list empty', r.text == '', r.text[:300])
        r = d.post_form('/minimail/sendMessage', {'recipientIds': str(alice), 'subject': 's', 'body': 'banned'})
        check('banned user cannot send', r.text == '' and rows("message='banned'") == 0, r.text[:300])

        err = web.error_log()
        check('error.web.log empty', err.strip() == '', err)
finally:
    drop_db(DB)

print('\n%d failure(s)' % len(fails) + (': ' + ', '.join(fails) if fails else ''))
sys.exit(1 if fails else 0)
