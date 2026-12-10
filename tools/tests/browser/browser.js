// Real browser pass over Kepler-Web (Chromium via Playwright). Started by browser.py, which passes the ports and
// test accounts as JSON in argv[2] and checks the SSO ticket against the DB and the game server afterwards.
// Prints one line per check ("<name> OK|FAIL <info>") and a last line "RESULT <json>".
//
// The Havana web-gallery (CSS/JS under /web-gallery) is not in the repo: its 404s and the ReferenceErrors of inline
// scripts calling gallery code ($, HabboView, ...) are expected. Those globals are replaced by inert stubs so the
// rest of our inline scripts still runs; any other page error, a 4xx/5xx of our own pages or a script that does not
// parse fails the run.
const { chromium } = require('playwright');

const cfg = JSON.parse(process.argv[2]);
const base = cfg.base;
const fails = [];
const nav = [];        // [status, path] of every document load
const errors = [];     // page errors and console errors that are not explained by the missing gallery
const missing = new Set(); // own URLs answered with 404 because the gallery/static files are not there
const external = new Set();
let expected = null; // [status, path] of the one error response the current step provokes

function check(name, cond, info) {
    console.log(name.padEnd(66) + (cond ? ' OK' : ' FAIL ' + String(info === undefined ? '' : info).slice(0, 600)));
    if (!cond) fails.push(name);
    return cond;
}

// Globals and Prototype methods the templates take from the web-gallery JS
const GALLERY = ['$', '$$', 'Ajax', 'Effect', 'Class', 'Form', 'Builder', 'Draggable', 'Droppables', 'Sortable', 'Dialog',
    'HabboView', 'Rounder', 'L10N', 'Overlay', 'LoginFormUI', 'SWFObject', 'PurseHabblet', 'HabboCounter', 'HabboClient',
    'HabboClientUtils', 'ShockwaveInstallation', 'Pngfix', 'GroupPurchase', 'TagFight', 'Discussions', 'NewsPromo',
    'PaymentMethodHabblet', 'FaqItems', 'ActiveHabbosHabblet', 'BadgesWidget', 'FriendManagement', 'FriendsWidget',
    'GroupInfoWidget', 'GuestbookWidget', 'HabboSearchHabblet', 'HighscoreHabblet', 'LinkTool', 'MemberWidget',
    'MiniMail', 'MoreDataHelper', 'RatingWidget', 'RoomListHabblet', 'WebStore', 'Utils', 'Cookie', 'ClientMessageHandler',
    'openOrFocusHabbo', 'log', 'ensureOpenerIsLoggedIn', 'showEditErrorDialog', 'initDraggableDialog',
    'CurrentRoomEvents', 'Pinger', 'Tooltip', 'Habbo', 'HabboFriendsPage', 'RoomSelectionHabblet', 'HabboHome', 'Control',
    'observeAnim'];

function stubGallery(names) {
    const stub = new Proxy(function () {}, {
        get: (t, k) => k === Symbol.toPrimitive ? () => '' : (k === 'then' || typeof k === 'symbol' ? undefined : stub),
        apply: () => stub, construct: () => stub, set: () => true,
    });
    for (const n of names) if (!(n in window)) window[n] = stub;
    for (const m of ['observe', 'stop', 'element', 'findElement']) if (!Event[m]) Event[m] = stub;
    if (!document.observe) document.observe = stub;
    for (const m of ['hide', 'show', 'remove', 'scrollTo', 'update']) if (!Element[m]) Element[m] = stub;
    for (const m of ['observe', 'hasClassName', 'addClassName', 'removeClassName', 'up', 'down', 'getValue', 'update', 'show', 'hide'])
        if (!(m in HTMLElement.prototype)) HTMLElement.prototype[m] = stub;
    for (const m of ['each', 'invoke', 'pluck']) if (!(m in Array.prototype)) Object.defineProperty(Array.prototype, m, { value: stub });
}

const GALLERY_PATHS = /^\/(web-gallery|c_images|habbo-imaging|public\/hk)\//; // operator files (web-gallery, news images, imager, HK CSS)

async function main() {
    const browser = await chromium.launch();
    const ctx = await browser.newContext({ deviceScaleFactor: 1, viewport: { width: 1100, height: 900 } });
    await ctx.addInitScript(stubGallery, GALLERY);
    await ctx.route(u => !u.href.startsWith(base + '/'), r => { external.add(new URL(r.request().url()).host); return r.abort(); });

    const watch = (page, who) => {
        page.on('pageerror', e => errors.push(who + ' ' + page.url().slice(base.length) + ': ' + String(e)));
        page.on('console', m => {
            if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errors.push(who + ' console: ' + m.text());
        });
        page.on('response', r => {
            const u = r.url();
            if (!u.startsWith(base + '/')) return;
            const path = u.slice(base.length).split('?')[0];
            if (r.request().isNavigationRequest() && r.request().frame() === page.mainFrame()) nav.push([r.status(), who + ' ' + path]);
            if (r.status() === 404 && GALLERY_PATHS.test(path)) missing.add(path.split('/').slice(0, 3).join('/'));
            else if (expected && r.status() === expected[0] && path === expected[1]) expected = null;
            else if (r.status() >= 400) errors.push(who + ' ' + page.url().slice(base.length) + ': HTTP ' + r.status() + ' ' + path);
        });
    };
    const page = await ctx.newPage();
    watch(page, 'user');
    const shot = name => page.screenshot({ path: cfg.shots + '/' + name + '.png' }).catch(() => {});
    const text = () => page.innerText('body');
    const path = () => page.url().slice(base.length);
    // submit a form like a click on its submit button; forms whose only button is gallery JS (purse) get Enter
    const clickSubmit = async (form) => {
        await Promise.all([page.waitForNavigation(), page.locator(form + ' [type=submit]').first().click()]);
    };
    const result = {};

    // ---- front page, register
    let r = await page.goto(base + '/');
    check('GET / 200', r.status() === 200, r.status());
    check('front page has the login form', await page.locator('form[action="' + base + '/account/submit"] input[name=password]').count() > 0);
    await shot('01_index');
    await page.click('a.login-register-link');
    check('register link -> /register', path() === '/register', path());
    check('no captcha with registration.captcha=false', await page.locator('img[src*="captcha"]').count() === 0);
    await page.fill('#register-name', cfg.newName);
    await page.check('input[name="bean.gender"][value="F"]');
    await page.fill('#register-password', 'Browser1pass');
    await page.fill('#register-password2', 'Browser1pass');
    await page.selectOption('#bean_day', '7');
    await page.selectOption('#bean_month', '4');
    await page.selectOption('#bean_year', '1995');
    await page.fill('#register-email', cfg.newName + '@example.com');
    await page.fill('#register-email2', cfg.newName + '@example.com');
    await page.check('#register-terms-check');
    await shot('02_register');
    await clickSubmit('#registerform');
    check('register -> /me', path() === '/me', path() + ' ' + (await text()).slice(0, 300));
    check('/me greets the new user', (await text()).includes(cfg.newName));
    await shot('03_me');

    // ---- logout, wrong password, login
    await Promise.all([page.waitForNavigation(), page.click('input[value="Sign Out"]')]);
    check('Sign Out shows the logout page', /signed out|logged out|see you/i.test(await text()), (await text()).slice(0, 200));
    r = await page.goto(base + '/me');
    check('/me after logout -> front page', path() === '/' || path().startsWith('/?'), path());
    await page.goto(base + '/community'); // the header's login box (logged out pages)
    await page.fill('#login-form #login-username', cfg.newName);
    await page.fill('#login-form #login-password', 'wrongpass1');
    await clickSubmit('#login-form');
    check('wrong password (header login) -> error on front page', (await text()).includes('Incorrect username or password'), path());
    check('username kept in the form', await page.inputValue('#login-username') === cfg.newName);
    await page.fill('#login-password', 'Browser1pass');
    await clickSubmit('form.login-habblet');
    check('login -> /me', path() === '/me', path());

    // ---- client page: sw* params carry the SSO ticket
    r = await page.goto(base + '/client');
    check('GET /client 200', r.status() === 200, r.status());
    const params = await page.$$eval('object#habbo param', ps => Object.fromEntries(ps.map(p => [p.name, p.value])));
    const embed = await page.$eval('object#habbo embed', e => Object.fromEntries([...e.attributes].map(a => [a.name, a.value])));
    const ticket = ((params.sw6 || '').match(/;sso\.ticket=([^;]+)/) || [])[1];
    check('object sw6 = use.sso.ticket=1;sso.ticket=<uuid>', /^use\.sso\.ticket=1;sso\.ticket=[0-9a-f-]{36}$/.test(params.sw6 || ''), params.sw6);
    check('embed sw1..sw6 equal the object params', ['sw1', 'sw2', 'sw3', 'sw4', 'sw5', 'sw6'].every(k => embed[k] === params[k]), JSON.stringify({ params, embed }));
    check('sw2 = game host/port from loader.game.*', params.sw2 === 'connection.info.host=127.0.0.1;connection.info.port=' + cfg.gamePort, params.sw2);
    check('sw4 = MUS host/port from loader.mus.*', params.sw4 === 'connection.mus.host=127.0.0.1;connection.mus.port=' + cfg.musPort, params.sw4);
    check('sw1 site.url / sw3 reload url use site.path', params.sw1 === 'site.url=' + base + ';url.prefix=' + base && params.sw3 === 'client.reload.url=' + base + '/client', params.sw1 + ' ' + params.sw3);
    check('src = loader.dcr, sw5 = external variables/texts', params.src === cfg.dcr && /^external\.variables\.txt=\S+;external\.texts\.txt=\S+$/.test(params.sw5 || ''), params.src + ' ' + params.sw5);
    result.ssoTicket = ticket;
    await shot('04_client');

    // ---- news (article created later by staff is checked there); list page works without articles too
    r = await page.goto(base + '/articles');
    check('GET /articles 200', r.status() === 200, r.status());

    // ---- account settings: motto, password with the old password check
    r = await page.goto(base + '/profile');
    check('GET /profile 200 with motto form', r.status() === 200 && await page.locator('#profileForm #avatarmotto').count() === 1, r.status());
    await page.fill('#avatarmotto', 'Browser motto');
    await clickSubmit('#profileForm');
    check('motto saved (form shows it)', await page.inputValue('#avatarmotto') === 'Browser motto', path());
    await page.goto(base + '/profile?tab=4');
    await page.fill('#currentpassword', 'notmypass1');
    await page.fill('#bean_password', 'Browser2pass');
    await page.fill('#bean_retypedPassword', 'Browser2pass');
    await clickSubmit('#pwform');
    const pwText = await text();
    check('wrong current password is rejected', /password/i.test(pwText) && await page.locator('.rounded-red').count() > 0, pwText.slice(0, 300));
    await page.goto(base + '/profile?tab=4'); // a fresh form, as a user would after the error
    await page.fill('#currentpassword', 'Browser1pass');
    await page.fill('#bean_password', 'Browser2pass');
    await page.fill('#bean_retypedPassword', 'Browser2pass');
    await clickSubmit('#pwform');
    check('password change accepted', await page.locator('.rounded-red').count() === 0 && await page.locator('.rounded').count() > 0, (await text()).slice(0, 300));
    await shot('05_profile');

    // ---- credits: purse voucher form (the gallery's PurseHabblet would post it via ajax; Enter submits it natively)
    r = await page.goto(base + '/credits');
    check('GET /credits 200 with the voucher form', r.status() === 200 && await page.locator('#voucher-form input[name=voucherCode]').count() === 1, r.status());
    const before = parseInt(await page.innerText('.purse-balance-amount'), 10);
    await page.fill('#purse-habblet-redeemcode-string', cfg.voucher);
    await Promise.all([page.waitForNavigation(), page.press('#purse-habblet-redeemcode-string', 'Enter')]);
    check('voucher redeemed in the purse', /redeemed|success/i.test(await page.innerText('#purse-redeem-result')), await page.innerText('#purse-redeem-result'));
    check('purse balance +' + cfg.voucherCredits, parseInt(await page.innerText('.purse-balance-amount'), 10) === before + cfg.voucherCredits, await page.innerText('.purse-balance-amount'));
    await shot('06_credits');

    // ---- home page of the friend (guestbook needs gallery JS: only the page view)
    r = await page.goto(base + '/home/' + cfg.friend);
    check('GET /home/<friend> 200', r.status() === 200 && (await text()).includes(cfg.friend), r.status());
    await shot('07_home');
    r = await page.goto(base + '/home/' + cfg.newName);
    check('GET own home 200', r.status() === 200, r.status());
    await page.goto(base + '/tag');
    await page.fill('form[name=tag_search_form] input[name=tag]', 'browsertag');
    await Promise.all([page.waitForNavigation(), page.press('form[name=tag_search_form] input[name=tag]', 'Enter')]);
    check('tag search form -> /tag/search?tag=', path() === '/tag/search?tag=browsertag' && (await text()).includes('No results found'), path());
    for (const p of ['/community', '/credits/history', '/club', '/games', '/help', '/credits/collectables', '/tag']) {
        r = await page.goto(base + p);
        check('GET ' + p + ' 200', r.status() === 200, r.status());
    }

    // ---- housekeeping: normal user is denied
    r = await page.goto(base + cfg.hk);
    check('HK as normal user: login form, no dashboard', r.status() === 200 && await page.locator('input[name=hkpassword]').count() === 1);
    await page.fill('input[name=hkusername]', cfg.newName);
    await page.fill('input[name=hkpassword]', 'Browser2pass');
    await clickSubmit('form.form-signin');
    check('HK login as rank 1 denied', /permission/i.test(await text()) && await page.locator('input[name=hkpassword]').count() === 1, (await text()).slice(0, 300));
    r = await page.goto(base + cfg.hk + '/articles/create');
    check('HK create page not reachable for rank 1', await page.locator('input[name=csrf]').count() === 0, path());

    // ---- housekeeping: staff (own browser context = own session) creates an article via the real form
    const sctx = await browser.newContext({ deviceScaleFactor: 1, viewport: { width: 1100, height: 900 } });
    await sctx.addInitScript(stubGallery, GALLERY);
    await sctx.route(u => !u.href.startsWith(base + '/'), r => { external.add(new URL(r.request().url()).host); return r.abort(); });
    const sp = await sctx.newPage();
    watch(sp, 'staff');
    r = await sp.goto(base + cfg.hk);
    await sp.fill('input[name=hkusername]', cfg.staff);
    await sp.fill('input[name=hkpassword]', cfg.staffPassword);
    await Promise.all([sp.waitForNavigation(), sp.click('form.form-signin [type=submit]')]);
    check('HK login as staff -> dashboard', sp.url().startsWith(base + cfg.hk) && await sp.locator('input[name=hkpassword]').count() === 0, sp.url());
    await sp.screenshot({ path: cfg.shots + '/08_hk_dashboard.png' });
    await sp.goto(base + cfg.hk + '/articles/create');
    const csrfInput = 'form[action$="/articles/create"] input[name=csrf]'; // the header's logout form has one too
    const csrf = await sp.locator(csrfInput).inputValue().catch(() => '');
    check('HK article form has a CSRF token', csrf.length >= 16, csrf);
    await sp.fill('input[name=title]', 'Browser news');
    await sp.selectOption('select[name=categories]', ['2']);
    await sp.fill('input[name=shortstory]', 'Short <b>story</b>');
    await sp.fill('#fullstory', '[b]Full[/b] story from the browser');
    await sp.click('button:has-text("Preview")');
    await sp.waitForFunction(() => document.getElementById('news-preview').innerHTML.includes('Full'), null, { timeout: 5000 }).catch(() => {});
    check('HK preview button (inline script) renders BBCode', (await sp.innerHTML('#news-preview')).includes('<b>Full</b>'), await sp.innerHTML('#news-preview'));
    await sp.check('input[name=published]');
    // a stale token must be refused
    await sp.evaluate(sel => { document.querySelector(sel).value = 'wrong'; }, csrfInput);
    expected = [403, cfg.hk + '/articles/create'];
    const [denied] = await Promise.all([sp.waitForNavigation(), sp.click('button:has-text("Save Article")')]);
    check('HK article with wrong CSRF token -> 403', denied.status() === 403 && expected === null, denied.status());
    await sp.goto(base + cfg.hk + '/articles/create');
    await sp.fill('input[name=title]', 'Browser news');
    await sp.selectOption('select[name=categories]', ['2']);
    await sp.fill('input[name=shortstory]', 'Short <b>story</b>');
    await sp.fill('#fullstory', '[b]Full[/b] story from the browser');
    await sp.check('input[name=published]');
    await Promise.all([sp.waitForNavigation(), sp.click('button:has-text("Save Article")')]);
    check('HK article saved -> article list', sp.url() === base + cfg.hk + '/articles' && (await sp.innerText('body')).includes('The article was saved'), sp.url() + ' ' + (await sp.innerText('body')).slice(0, 300));
    await sp.screenshot({ path: cfg.shots + '/09_hk_articles.png' });

    // ---- more housekeeping forms: user search -> edit -> credits, ban/unban (confirm dialog), room ads (form= inputs)
    sp.on('dialog', d => d.accept());
    const hkAlert = async () => (await sp.locator('.alert').allInnerTexts()).join(' | ');
    const submitIn = async (form) => Promise.all([sp.waitForNavigation(), sp.locator(form).locator('[type=submit]').first().click()]);
    await sp.goto(base + cfg.hk + '/users/search');
    await sp.selectOption('select[name=field]', 'username');
    await sp.fill('input[name=query]', cfg.friend);
    await submitIn('form[action$="/users/search"]');
    check('HK user search finds the friend', (await sp.locator('td a:has-text("' + cfg.friend + '")').count()) === 1, sp.url());
    await Promise.all([sp.waitForNavigation(), sp.click('td a:has-text("' + cfg.friend + '")')]);
    await sp.fill('input[name=amount]', '100');
    await submitIn('form:has(input[name=amount])');
    check('HK give credits', (await hkAlert()).includes('changed by 100'), await hkAlert());
    await sp.goto(base + cfg.hk + '/bans');
    await sp.fill('form[action$="/bans/ban"] input[name=username]', cfg.friend);
    await sp.fill('form[action$="/bans/ban"] input[name=reason]', 'browser test');
    await submitIn('form[action$="/bans/ban"]');
    check('HK ban user', (await hkAlert()).includes('has been banned') && (await sp.innerText('table')).includes('browser test'), await hkAlert());
    await submitIn('form[action$="/bans/unban"]');
    check('HK unban (confirm dialog accepted)', (await hkAlert()).includes('ban was removed'), await hkAlert());
    await sp.goto(base + cfg.hk + '/room_ads');
    await sp.fill('form[action$="/room_ads/create"] input[name=roomid]', String(cfg.roomId));
    await sp.fill('form[action$="/room_ads/create"] input[name=image]', 'https://example.com/ad.png');
    await submitIn('form[action$="/room_ads/create"]');
    check('HK create room ad', (await sp.locator('form[action$="/room_ads/save"]').count()) === 1, await hkAlert());
    await sp.fill('input[form^="ad-"][name=image]', 'https://example.com/ad2.png');
    await submitIn('form[action$="/room_ads/save"]');
    check('HK save room ad (inputs outside the form via form=)', await sp.inputValue('input[form^="ad-"][name=image]') === 'https://example.com/ad2.png', await hkAlert());
    await sp.screenshot({ path: cfg.shots + '/10_hk_room_ads.png' });

    await Promise.all([sp.waitForNavigation(), sp.click('form[action$="/logout"] [type=submit]')]);
    check('HK logout', (await sp.locator('input[name=hkpassword]').count()) === 1, sp.url());

    // ---- the user reads the new article
    await page.goto(base + '/articles');
    const link = page.locator('a:has-text("Browser news")').first();
    check('news list links the new article', await link.count() === 1);
    if (await link.count()) {
        await Promise.all([page.waitForNavigation(), link.click()]);
        const body = await text();
        check('article page shows the story (BBCode, short story escaped)', /^\/articles\/\d+-/.test(path()) && body.includes('Full story from the browser') && (await page.content()).includes('<b>Full</b>')
            && (await page.innerText('p.summary')).includes('Short <b>story</b>') && await page.locator('p.summary b').count() === 0, path());
        await shot('11_article');
    }
    r = await page.goto(base + '/me');
    check('/me lists the new article', (await text()).includes('Browser news'));

    result.nav = nav;
    result.errors = errors;
    result.galleryMissing = [...missing].sort();
    result.external = [...external].sort();
    await browser.close();
    return result;
}

main().then(result => {
    check('no 4xx/5xx of own pages, no unexplained page or console error', result.errors.length === 0, result.errors.join('\n'));
    console.log('RESULT ' + JSON.stringify(Object.assign(result, { fails })));
    process.exit(fails.length ? 1 : 0);
}, e => {
    console.log('browser pass aborted FAIL ' + (e && e.stack || e));
    console.log('RESULT ' + JSON.stringify({ fails: fails.concat('aborted'), errors }));
    process.exit(1);
});
