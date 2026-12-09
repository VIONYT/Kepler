package org.alexdev.http.kepler.controllers.site;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.CommunityDao;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.dao.NewsDao;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.dao.mysql.MessengerDao;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.util.DateUtil;
import org.alexdev.kepler.util.config.GameConfiguration;
import org.apache.commons.lang3.tuple.Pair;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class AccountController {
    private static final int MAX_FAILED_LOGINS = 5; // per account and IP
    private static final int MAX_FAILED_LOGINS_PER_ACCOUNT = 50; // all IPs together, against distributed guessing
    private static final long FAILED_LOGIN_WINDOW = TimeUnit.MINUTES.toSeconds(15);

    // "userId|ip" and "userId" -> {attempts, start of the window}; only existing accounts
    private static final Map<String, long[]> failedLogins = new ConcurrentHashMap<>();

    /**
     * Login form (POST username, password). Same message for unknown user and wrong password; at most
     * 5 attempts per account and IP in 15 minutes.
     */
    public static void submit(WebConnection webConnection) {
        if (!SessionUtil.isPost(webConnection)) {
            webConnection.redirect("/");
            return;
        }

        String username = webConnection.post().getString("username").trim();
        PlayerDetails details = new PlayerDetails();
        String error = authenticate(details, username, SessionUtil.getRawPost(webConnection, "password"), SessionUtil.getIpAddress(webConnection));

        if (error != null) {
            loginFailed(webConnection, username, error);
            return;
        }

        SessionUtil.logIpAddress(webConnection, details.getId()); // before isBanned(), it checks the latest IP
        var ban = details.isBanned();

        if (ban != null) {
            showBanned(webConnection, ban);
            return;
        }

        SessionUtil.login(webConnection, details.getId());
        webConnection.redirect("/me");
    }

    /**
     * Check a username and password (also used by the housekeeping login). At most 5 attempts per account and
     * client IP (so others cannot lock a known staff name out) and 50 per account in 15 minutes; one message for
     * unknown user and wrong password.
     *
     * @param details filled with the user on success
     * @param ip the client IP (SessionUtil.getIpAddress)
     * @return null on success, else the error message
     */
    public static String authenticate(PlayerDetails details, String username, String password, String ip) {
        if (username.isEmpty() || username.length() > 255 || password.isEmpty() || password.length() > 256) {
            return "Incorrect username or password";
        }

        // keyed by account id: collation variants of a name ("alice", "Àlice") share one counter
        int userId = PlayerDao.getId(username);

        if (userId <= 0) {
            return "Incorrect username or password";
        }

        long now = DateUtil.getCurrentTimeSeconds();

        String key = userId + "|" + ip;

        if (failedLogins.size() > 10000) {
            failedLogins.values().removeIf(f -> now - f[1] >= FAILED_LOGIN_WINDOW);
        }

        // reserve the attempt before the (slow) password check, so parallel requests cannot all pass; | counts both
        if (countAttempt(key, now) > MAX_FAILED_LOGINS | countAttempt(String.valueOf(userId), now) > MAX_FAILED_LOGINS_PER_ACCOUNT) {
            return "Too many failed attempts, please try again later";
        }

        if (!PlayerDao.login(details, username, password)) {
            return "Incorrect username or password";
        }

        failedLogins.remove(key);
        return null;
    }

    private static long countAttempt(String key, long now) {
        return failedLogins.compute(key, (k, f) -> f == null || now - f[1] >= FAILED_LOGIN_WINDOW ? new long[] { 1, now } : new long[] { f[0] + 1, f[1] })[0];
    }

    private static void loginFailed(WebConnection webConnection, String username, String message) {
        webConnection.session().set("alertMessage", message);
        webConnection.redirect("/?username=" + URLEncoder.encode(username, StandardCharsets.UTF_8));
    }

    /**
     * Personal start page.
     */
    public static void me(WebConnection webConnection) {
        var template = webConnection.template("me");
        PlayerDetails playerDetails = SessionUtil.getUser(webConnection, template);

        if (playerDetails == null) {
            return;
        }

        webConnection.session().set("page", "me");

        if (playerDetails.hasClubSubscription()) {
            template.set("hcDays", TimeUnit.SECONDS.toDays(playerDetails.getClubExpiration() - DateUtil.getCurrentTimeSeconds()));
        }

        template.set("mottoLength", ProfileController.MOTTO_LENGTH);
        template.set("lastOnline", playerDetails.getLastOnline() > 0 ? DateUtil.getDateAsString(playerDetails.getLastOnline()) : "never");
        template.set("articles", NewsDao.getArticles(NewsController.canSeeDrafts(playerDetails), 0, 5));

        webConnection.session().set("minimailLabel", "inbox");
        MinimailController.appendMessages(webConnection, template, playerDetails);
        template.set("unreadMinimail", MinimailController.countUnread(playerDetails));
        template.set("friendCount", MessengerDao.getFriends(playerDetails.getId()).size());
        template.set("groups", GroupsDao.getJoinedGroups(playerDetails.getId()));
        template.set("staffPickRooms", CommunityDao.getStaffPickRooms(10));
        template.set("staffPickGroups", CommunityDao.getRecommendedGroups(true));
        template.set("recommendedGroups", CommunityDao.getRecommendedGroups(false));
        template.render();
    }

    /**
     * Log out (POST only, the header has a small form for it).
     */
    public static void logout(WebConnection webConnection) {
        if (!SessionUtil.isPost(webConnection)) {
            webConnection.redirect("/");
            return;
        }

        SessionUtil.logout(webConnection);
        webConnection.session().set("page", "logout");
        webConnection.template("account/logout").render();
    }

    /**
     * Show the ban message and end the session.
     *
     * @param webConnection the connection
     * @param ban the ban reason and expiry (unix time)
     */
    public static void showBanned(WebConnection webConnection, Pair<String, Long> ban) {
        SessionUtil.logout(webConnection);

        var template = webConnection.template("account/banned");
        template.set("bannedMsg", String.format("You have been banned from %s. The reason for the ban is \"%s\". The ban will expire at %s.",
                GameConfiguration.getInstance().getString("site.name"), ban.getKey(), DateUtil.getDateAsString(ban.getValue())));
        template.render();
    }
}
