#!/usr/bin/env python3
"""Kepler-Web news e2e: /articles list/single/archive/category, drafts, 404s, XSS, /me news box, future publish, news box with 1-4 articles."""
import html, os, re, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_news'
fails = []


def check(name, cond, info=''):
    print('%-62s %s %s' % (name, 'OK' if cond else 'FAIL', '' if cond else str(info)[:600]))
    if not cond:
        fails.append(name)


def art(title, short='', full='', days=0, published=1, author_id=0, override='', future=0, cats=(), image=''):
    q = lambda v: "'%s'" % str(v).replace("\\", "\\\\").replace("'", "''")
    aid = int(sql(DB, "INSERT INTO site_articles (title, author_id, author_override, short_story, full_story, topstory, "
                      "article_image, is_published, is_future_published, created_at) VALUES (%s,%d,%s,%s,%s,'ts.gif',%s,%d,%d,"
                      "NOW() - INTERVAL %d DAY); SELECT LAST_INSERT_ID();"
                      % (q(title), author_id, q(override), q(short), q(full), q(image), published, future, days)).split()[-1])
    for c in cats:
        sql(DB, "INSERT INTO site_articles_categories (article_id, category_id) VALUES (%d, %d)" % (aid, c))
    return aid


create_db(DB)
staff = create_web_user(DB, 'staffy', 'secret123', rank=7)
create_web_user(DB, 'normalo', 'secret123', rank=1)

a_today = art('Welcome to <b>Kepler</b>!', short='Short <i>story</i> & more', days=0, author_id=staff, cats=(2, 7),
              full='Hello [b]world[/b]\nline2 <script>alert(1)</script> [url=javascript:alert(1)]x[/url] '
                   '[url=https://example.com/a]link[/url] [img]https://example.com/i.png[/img]')
a_yday = art('Yesterday news', short='yday', days=1, override='The Team', cats=(1,))
a_week = art('Week news', days=4)
a_old = art('Old news from last year', days=200, cats=(2,))
a_ancient = art('Ancient news', days=400, cats=(2,))       # older than a year: archive/category only
a_draft = art('Secret draft', short='draft short', days=0, published=0)
a_future = art('Future article', days=-1, published=0, future=1)   # date tomorrow: not yet published
a_due = art('Due article', days=2, published=0, future=1)          # date passed: watchdog publishes it
# review finding: nested [url] in [img=alt] produced raw quotes in alt -> onerror attribute (stored XSS)
a_imgxss = art('Img alt xss', days=3, full='[img=[url=http://a/src=]x[/url][url=http://b/onerror=location=/javascript:void%28document.body.innerHTML%3D%27PWNED%27%29/.source//]y[/url]]http://c/i.png[/img] [img=Nice "pic"]http://c/ok.png[/img]')

try:
    with WebServer(DB) as web:
        g = WebClient(web.port)   # guest

        r = g.get('/articles')
        t = r.text
        check('/articles 200', r.status == 200, r)
        check('/articles shows newest article', 'Welcome to &lt;b&gt;Kepler&lt;/b&gt;!</h2>' in t, t[-3000:])
        check('title + short story escaped (no raw tags)', '<b>Kepler</b>' not in t and 'Short <i>story</i>' not in t
              and 'Short &lt;i&gt;story&lt;/i&gt; &amp; more' in t)
        check('body BBCode rendered', '<b>world</b>' in t and '<br>line2' in t, t)
        check('body <script> escaped', '<script>alert(1)</script>' not in t and '&lt;script&gt;alert(1)&lt;/script&gt;' in t)
        check('no javascript: link', 'href="javascript' not in t)
        check('https link + image allowed', 'href="https://example.com/a"' in t and 'https://example.com/i.png' in t)
        check('author name from author_id', '- staffy</div>' in t)
        check('categories linked', '/articles/category/events">Events</a>' in t and '/articles/category/technical_updates">Technical Updates</a>' in t)
        check('sidebar groups Today/Yesterday/Last week', all(h in t for h in ('<h2>Today</h2>', '<h2>Yesterday</h2>', '<h2>Last week</h2>')))
        check('sidebar hides "This year" when recent news exists', 'Old news from last year' not in t)
        check('list holds no article older than a year', 'Ancient news' not in t)
        check('guest does not see draft', 'Secret draft' not in t and 'DRAFT:' not in t)
        check('future article hidden', 'Future article' not in t)
        check('More news link to archive', '/articles/archive">More news' in t)
        check('News header tab selected on /articles', '<strong>News</strong>' in t)
        t2 = g.get('/').text
        check('frontpage latest news box (3, escaped, no draft)', 'id="landing-news"' in t2 and t2.count('newsitem-date') == 3
              and 'Welcome to &lt;b&gt;Kepler&lt;/b&gt;!</a>' in t2 and 'Secret draft' not in t2, t2[-3000:])

        url = re.search(r'/articles/(%d-[a-z0-9-]+)"' % a_yday, t)
        check('article url id-slug', url and url.group(1) == '%d-yesterday-news' % a_yday, url and url.group(1))
        r = g.get('/articles/%d-yesterday-news' % a_yday)
        check('single article 200', r.status == 200 and 'Yesterday news</h2>' in r.text, r)
        check('author override shown', '- The Team</div>' in r.text)
        check('current article marked in sidebar', 'class="article-5">Yesterday news' in r.text)
        check('id without slug works', g.get('/articles/%d' % a_yday).status == 200)
        check('wrong slug still finds id', 'Yesterday news</h2>' in g.get('/articles/%d-whatever' % a_yday).text)

        t = g.get('/articles/%d' % a_imgxss).text
        imgs = [i for i in re.findall(r'<img[^>]*>', t) if 'alt=' in i or 'http://c/' in i]   # tag up to its first '>', as a browser reads it
        check('img alt: nested [url] cannot add attributes', '<img alt="Nice' in t
              and all(re.fullmatch(r'<img (alt="[^"<>]*" )?src="[^"<>]*"/>', i) for i in imgs), imgs)
        check('img alt: plain alt still rendered (escaped)', '<img alt="Nice &quot;pic&quot;" src="http://c/ok.png"/>' in t, imgs)

        # 404s
        for path in ('/articles/999999-nope', '/articles/%d-secret-draft' % a_draft, '/articles/%d' % a_future,
                     '/articles/category/nope', '/articles/abc', '/articles/1-x/y/z', '/articles/99999999999999999999-x'):
            r = g.get(path)
            check('404 %s' % path, r.status == 404, r)

        # archive by month
        r = g.get('/articles/archive')
        t = r.text
        check('archive 200 grouped by month', r.status == 200 and 'Old news from last year' in t
              and re.search(r'<h2>[A-Z][a-z]+ \d{4}</h2>', t), t[-2000:])
        check('archive also lists articles older than a year', '/articles/%d-ancient-news/in/archive"' % a_ancient in t)
        check('archive links keep /in/archive', '/articles/%d-old-news-from-last-year/in/archive"' % a_old in t)
        check('archive has no More news link', 'More news &raquo;</a>' not in t.split('article-archive')[1].split('column2')[0])
        r = g.get('/articles/%d-old-news-from-last-year/in/archive' % a_old)
        check('article inside archive view', r.status == 200 and 'Old news from last year</h2>' in r.text and '/in/archive"' in r.text)

        # category
        r = g.get('/articles/category/events')
        t = r.text
        check('category events 200', r.status == 200, r)
        side = t.split('article-archive')[1].split('column2')[0]
        check('category lists only its articles', 'Welcome to' in side and 'Old news' in side and 'Ancient news' in side
              and 'Yesterday news' not in side, side)
        check('category links keep /in/category', '/in/category/events"' in t)
        r = g.get('/articles/%d/in/category/fansites' % a_yday)
        check('article in category view', r.status == 200 and 'Yesterday news</h2>' in r.text)

        # staff sees drafts, normal user does not
        s = WebClient(web.port)
        s.post_form('/account/submit', {'username': 'staffy', 'password': 'secret123'})
        r = s.get('/articles/%d' % a_draft)
        check('staff can open draft (marked DRAFT)', r.status == 200 and 'DRAFT: Secret draft</h2>' in r.text, r)
        check('staff sidebar shows draft', 'DRAFT: Secret draft' in s.get('/articles').text)
        r = s.get('/me')
        check('staff /me news box shows draft with *', r.status == 200 and '*Secret draft' in r.text)
        n = WebClient(web.port)
        n.post_form('/account/submit', {'username': 'normalo', 'password': 'secret123'})
        check('normal user: draft 404', n.get('/articles/%d' % a_draft).status == 404)
        r = n.get('/me')
        t = r.text
        check('/me news box 200', r.status == 200 and 'id="newspromo"' in t, r)
        check('/me topstory = newest, escaped', 'Welcome to &lt;b&gt;Kepler&lt;/b&gt;!</a></h3>' in t and 'Short &lt;i&gt;story' in t)
        check('/me news box no draft', 'Secret draft' not in t)
        check('/me 3 topstories + widelist', t.count('class="topstory"') == 3 and t.count('newsitem-date') == 2, t.count('class="topstory"'))
        check('/me has News tab link', '/articles">News</a>' in t)
        check('/me topstory image path', '/c_images/Top_Story_Images/ts.gif' in t)

        # future publishing by the watchdog (runs at start and every 30 s)
        deadline = time.time() + 40
        while time.time() < deadline and g.get('/articles/%d' % a_due).status != 200:
            time.sleep(2)
        check('due future article published by watchdog', g.get('/articles/%d' % a_due).status == 200)
        check('not-yet-due future article stays hidden', g.get('/articles/%d' % a_future).status == 404)
        check('DB flag set only for due article', sql(DB, "SELECT id FROM site_articles WHERE is_future_published=1 AND is_published=1").split() == [str(a_due)])

        # only old news: "This year" group
        sql(DB, "UPDATE site_articles SET is_published = (id = %d)" % a_old)
        t = g.get('/articles').text
        check('only old news -> This year group', '<h2>This year</h2>' in t and 'Old news from last year</h2>' in t)

        # only news older than a year: shown as the current article, the date list stays empty (as before)
        sql(DB, "UPDATE site_articles SET is_published = (id = %d)" % a_ancient)
        t = g.get('/articles').text
        check('only ancient news -> current article, empty list', 'Ancient news</h2>' in t and '<h2>This year</h2>' not in t
              and 'Ancient news&nbsp;' not in t, t[-3000:])
        check('ancient news still in the archive', 'Ancient news&nbsp;' in g.get('/articles/archive').text)

        # no articles: placeholder
        sql(DB, "UPDATE site_articles SET is_published = 0")
        r = g.get('/articles')
        check('no news -> placeholder 200', r.status == 200 and 'There is no news.' in r.text, r)
        r = n.get('/me')
        check('/me without news 200', r.status == 200 and 'There is no news.' in r.text, r)

        # news box with 1..4 published articles (1-2 articles used to give a 500 on /me and /community)
        for i in range(1, 5):
            art('Slice %d' % i)
            for path in ('/me', '/community'):
                r = n.get(path)
                check('%d article(s): %s 200 with the newest article' % (i, path), r.status == 200 and ('Slice %d' % i) in r.text, r)

        time.sleep(1)
        err = web.error_log()
        check('error.web.log empty', err.strip() == '', err[-2000:])
finally:
    drop_db(DB)

print('\n%d failure(s)' % len(fails) + (': ' + ', '.join(fails) if fails else ''))
sys.exit(1 if fails else 0)
