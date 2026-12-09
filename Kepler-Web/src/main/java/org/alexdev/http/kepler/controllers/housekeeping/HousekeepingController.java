package org.alexdev.http.kepler.controllers.housekeeping;

import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.QueryStringDecoder;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.duckhttpd.util.config.Settings;
import org.alexdev.http.kepler.Routes;
import org.alexdev.http.kepler.controllers.site.AccountController;
import org.alexdev.http.kepler.dao.HousekeepingDao;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.player.PlayerRank;
import org.alexdev.kepler.util.config.GameConfiguration;
import org.apache.commons.lang3.math.NumberUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Housekeeping (staff pages): login gate, dashboard, logout. Every housekeeping page goes through {@link #gate}:
 * site login + housekeeping login (password asked again) + rank (setting housekeeping.min.rank, default moderator)
 * + the page's permission, and every POST must carry the session's CSRF token.
 */
public class HousekeepingController {
    public static final String PATH = "/" + Routes.HOUSEKEEPING_PATH;
    private static final String LOGGED_IN = "hk.authenticated";
    private static final String CSRF = "hk.csrf";
    private static final SecureRandom RANDOM = new SecureRandom();

    // Minimum rank per page (the housekeeping login rank is needed as well)
    private static final Map<String, PlayerRank> PERMISSIONS = Map.of(
            "bans", PlayerRank.MODERATOR,
            "transactions", PlayerRank.MODERATOR,
            "articles", PlayerRank.MODERATOR,
            "articles/any", PlayerRank.ADMINISTRATOR, // edit/delete articles of other authors
            "users", PlayerRank.ADMINISTRATOR,
            "room_ads", PlayerRank.ADMINISTRATOR,
            "room_badges", PlayerRank.ADMINISTRATOR, // hands out badges for good, like :givebadge
            "configuration", PlayerRank.ADMINISTRATOR);

    /**
     * What the logged in staff member may do, {{ hk.can('bans') }} in the templates.
     */
    public record Access(PlayerDetails user) {
        public boolean can(String permission) {
            return hasPermission(this.user, permission);
        }

        public PlayerDetails getUser() {
            return this.user;
        }
    }

    public static boolean hasPermission(PlayerDetails user, String permission) {
        int rank = user.getRank().getRankId();

        if (rank < GameConfiguration.getInstance().getInteger("housekeeping.min.rank")) {
            return false;
        }

        if (permission == null) {
            return true;
        }

        PlayerRank needed = PERMISSIONS.get(permission);
        return needed != null && rank >= needed.getRankId();
    }

    /**
     * Start a housekeeping page. Returns null if the request was already answered: redirect to the housekeeping
     * login (GET) or 403 (POST, missing permission, wrong CSRF token).
     *
     * @param permission the page permission, null = any housekeeping user
     * @return the template ("hk", "csrfToken", "hkPath" and "alertColour" set), or null
     */
    public static Template gate(WebConnection webConnection, String view, String permission) {
        if (!webConnection.session().getBoolean(LOGGED_IN) || !webConnection.session().getBoolean(SessionUtil.LOGGED_IN)) {
            deny(webConnection);
            return null;
        }

        Template template = webConnection.template(view);
        PlayerDetails user = (PlayerDetails) template.get("playerDetails");

        if (user == null || user.isBanned() != null || !hasPermission(user, null)) {
            webConnection.session().set(LOGGED_IN, false); // demoted, banned or deleted since the login
            deny(webConnection);
            return null;
        }

        if (!hasPermission(user, permission) || (SessionUtil.isPost(webConnection) && !isCsrfValid(webConnection))) {
            forbidden(webConnection);
            return null;
        }

        template.set("hk", new Access(user));
        template.set("csrfToken", webConnection.session().getString(CSRF));
        template.set("hkPath", GameConfiguration.getInstance().getString("site.path") + PATH);
        template.set("alertColour", webConnection.session().getString("alertColour"));
        return template;
    }

    private static void deny(WebConnection webConnection) {
        if (SessionUtil.isPost(webConnection)) {
            forbidden(webConnection);
        } else {
            webConnection.redirect(PATH);
        }
    }

    private static void forbidden(WebConnection webConnection) {
        webConnection.send(Settings.getInstance().getDefaultResponses().getResponse(HttpResponseStatus.FORBIDDEN, webConnection));
    }

    private static boolean isCsrfValid(WebConnection webConnection) {
        String token = webConnection.session().getString(CSRF);
        String sent = SessionUtil.getRawPost(webConnection, "csrf");
        return token != null && token.length() == 64 &&
                MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), sent.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Render, then drop the one-time alert.
     */
    public static void render(WebConnection webConnection, Template template, String pageName) {
        template.set("pageName", pageName);
        template.render();
        webConnection.session().set("alertMessage", ""); // not delete: duckHTTPD does not save an emptied session
    }

    /**
     * One-time message for the next housekeeping page.
     *
     * @param colour bootstrap alert colour: success, warning, danger
     */
    public static void alert(WebConnection webConnection, String colour, String message) {
        webConnection.session().set("alertColour", colour);
        webConnection.session().set("alertMessage", message);
    }

    /**
     * Write to housekeeping_audit_log as the logged in staff member.
     *
     * @param action "ban_user" or "housekeeping"
     */
    public static void log(Template template, String action, int targetId, String message, String notes) {
        HousekeepingDao.log(action, ((Access) template.get("hk")).user().getId(), targetId, message, notes);
    }

    /**
     * POST value as typed (duckHTTPD's post() HTML-unescapes), trimmed.
     */
    public static String post(WebConnection webConnection, String key) {
        return SessionUtil.getRawPost(webConnection, key).trim();
    }

    /**
     * All POST values of a repeated field (multi select).
     */
    public static List<String> postAll(WebConnection webConnection, String key) {
        return new QueryStringDecoder(webConnection.getRequestContent(), false).parameters().getOrDefault(key, List.of());
    }

    /**
     * Number from the query string or POST, -1 if missing or not a number.
     */
    public static int intParam(WebConnection webConnection, String key) {
        String value = SessionUtil.isPost(webConnection) ? post(webConnection, key) : webConnection.get().getString(key);
        return NumberUtils.toInt(value, -1);
    }

    /**
     * GET /allseeingeye/hk: login form, or the dashboard when logged in.
     */
    public static void dashboard(WebConnection webConnection) {
        if (!webConnection.session().getBoolean(LOGGED_IN)) {
            Template template = webConnection.template("housekeeping/login");
            template.set("alertColour", webConnection.session().getString("alertColour"));
            render(webConnection, template, "Login");
            return;
        }

        Template template = gate(webConnection, "housekeeping/dashboard", null);

        if (template == null) {
            return;
        }

        int page = Math.max(0, intParam(webConnection, "page"));
        boolean zeroCredits = webConnection.get().contains("zerocredits");
        String sortBy = "last_online".equals(webConnection.get().getString("sort")) ? "last_online" : "created_at";
        List<Map<String, Object>> players = HousekeepingDao.getPlayers(page, zeroCredits, sortBy);

        template.set("stats", HousekeepingDao.getStats());
        template.set("players", players.subList(0, Math.min(players.size(), HousekeepingDao.PAGE_SIZE)));
        template.set("hasNext", players.size() > HousekeepingDao.PAGE_SIZE);
        template.set("page", page);
        template.set("sortBy", sortBy);
        template.set("zeroCredits", zeroCredits);
        render(webConnection, template, "Dashboard");
    }

    /**
     * POST /allseeingeye/hk/login (hkusername, hkpassword): logs into the site and the housekeeping.
     */
    public static void login(WebConnection webConnection) {
        if (!SessionUtil.isPost(webConnection)) {
            webConnection.redirect(PATH);
            return;
        }

        PlayerDetails details = new PlayerDetails();
        String error = AccountController.authenticate(details, webConnection.post().getString("hkusername").trim(),
                SessionUtil.getRawPost(webConnection, "hkpassword"), SessionUtil.getIpAddress(webConnection));

        if (error != null) {
            alert(webConnection, "danger", error);
            webConnection.redirect(PATH);
            return;
        }

        SessionUtil.logIpAddress(webConnection, details.getId()); // before isBanned(), it checks the latest IP

        if (details.isBanned() != null || !hasPermission(details, null)) {
            alert(webConnection, "warning", "You don't have permission");
            webConnection.redirect(PATH);
            return;
        }

        SessionUtil.login(webConnection, details.getId()); // new session id
        webConnection.session().set(LOGGED_IN, true);
        webConnection.session().set(CSRF, HexFormat.of().formatHex(randomBytes()));
        HousekeepingDao.log("housekeeping", details.getId(), -1, "Housekeeping login", "");
        webConnection.redirect(PATH);
    }

    private static byte[] randomBytes() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    /**
     * POST /allseeingeye/hk/logout: leaves the housekeeping, the site login stays.
     */
    public static void logout(WebConnection webConnection) {
        if (gate(webConnection, "housekeeping/login", null) == null) {
            return;
        }

        if (!SessionUtil.isPost(webConnection)) {
            webConnection.redirect(PATH);
            return;
        }

        webConnection.session().set(LOGGED_IN, false);
        webConnection.session().set(CSRF, "");
        alert(webConnection, "success", "Successfully logged out!");
        webConnection.redirect(PATH);
    }
}
