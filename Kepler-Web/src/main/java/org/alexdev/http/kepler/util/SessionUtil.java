package org.alexdev.http.kepler.util;

import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.netty.handler.codec.http.cookie.CookieHeaderNames;
import io.netty.handler.codec.http.cookie.DefaultCookie;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.session.CookieSessionManager;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.controllers.site.AccountController;
import org.alexdev.http.kepler.dao.AccountDao;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.util.config.GameConfiguration;
import org.alexdev.kepler.server.netty.NettyPlayerNetwork;
import org.alexdev.kepler.util.config.ServerConfiguration;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class SessionUtil {
    public static final String USER_ID = "user.id";
    public static final String LOGGED_IN = "authenticated";
    private static final String PASSWORD_STAMP = "user.stamp";

    // session ids dropped by login/logout -> time dropped (ms); kept longer than duckHTTPD keeps session files
    private static final long REVOKED_LIFETIME = TimeUnit.HOURS.toMillis(48);
    private static final Map<String, Long> revoked = new ConcurrentHashMap<>();

    /**
     * Log the user in: new session id first (no session fixation), then store the user id.
     *
     * @param webConnection the connection
     * @param userId the user id
     */
    public static void login(WebConnection webConnection, int userId) {
        newSession(webConnection);
        webConnection.session().set(USER_ID, userId);
        webConnection.session().set(LOGGED_IN, true);
        webConnection.session().set(PASSWORD_STAMP, passwordStamp(userId));
    }

    /**
     * Log the session out if the account's password changed (or the account is gone) since its login, so a password
     * change ends every other session of the account. The password change itself logs in again with the new stamp.
     *
     * @param webConnection the connection
     */
    public static void dropIfPasswordChanged(WebConnection webConnection) {
        if (webConnection.session().getBoolean(LOGGED_IN)
                && !passwordStamp(webConnection.session().getInt(USER_ID)).equals(webConnection.session().getString(PASSWORD_STAMP))) {
            logout(webConnection);
        }
    }

    /**
     * SHA-256 of the stored password hash: binds a session to the password without keeping the hash in the session file.
     */
    private static String passwordStamp(int userId) {
        String hash = AccountDao.getPasswordHash(userId);

        try {
            return hash == null ? "" : HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(hash.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every JDK has SHA-256
        }
    }

    /**
     * Log the user out: the session data is dropped together with its id.
     *
     * @param webConnection the connection
     */
    public static void logout(WebConnection webConnection) {
        newSession(webConnection);
    }

    /**
     * Switch to a new, empty session and delete the old session file. Clearing the old file is not enough:
     * duckHTTPD does not rewrite a session file once its data is empty, so the old login would come back.
     * The old id is also remembered as revoked: a request still running on it can write its file again.
     *
     * @param webConnection the connection
     */
    private static void newSession(WebConnection webConnection) {
        File oldSession = webConnection.getSessionId().getSessionFile();
        long now = System.currentTimeMillis();

        revoked.values().removeIf(time -> now - time > REVOKED_LIFETIME);
        revoked.put(webConnection.getSessionId().getFingerprint(), now);

        webConnection.getSessionId().generateFingerprint();
        webConnection.session().getAttributes().clear();
        setSessionCookie(webConnection);

        if (oldSession != null) {
            oldSession.delete();
        }
    }

    /**
     * Drop the session if login/logout revoked its id: new empty session, and the old file is deleted again
     * in case a request that was running during the logout wrote it back.
     *
     * @param webConnection the connection
     */
    public static void dropIfRevoked(WebConnection webConnection) {
        if (!revoked.containsKey(webConnection.getSessionId().getFingerprint())) {
            return;
        }

        File oldSession = webConnection.getSessionId().getSessionFile();

        webConnection.getSessionId().generateFingerprint();
        webConnection.session().getAttributes().clear();

        if (oldSession != null) {
            oldSession.delete();
        }
    }

    /**
     * Get the logged in user of a page. Returns null if the response was already handled: redirect to the
     * frontpage when not logged in (or the account is gone), or the ban page when banned.
     *
     * @param webConnection the connection
     * @param template the page template (its start() loaded "playerDetails")
     * @return the user, or null
     */
    public static PlayerDetails getUser(WebConnection webConnection, Template template) {
        PlayerDetails playerDetails = (PlayerDetails) template.get("playerDetails");

        if (playerDetails == null) {
            webConnection.redirect("/");
            return null;
        }

        var ban = playerDetails.isBanned();

        if (ban != null) {
            AccountController.showBanned(webConnection, ban);
            return null;
        }

        return playerDetails;
    }

    /**
     * Set the session cookie (HttpOnly by duckHTTPD) with SameSite=Lax, so other sites cannot send POSTs with it.
     *
     * @param webConnection the connection
     */
    public static void setSessionCookie(WebConnection webConnection) {
        var cookie = (DefaultCookie) webConnection.cookies().set(CookieSessionManager.HTTPSESSID, webConnection.getSessionId().getFingerprint());
        cookie.setSameSite(CookieHeaderNames.SameSite.Lax);
        cookie.setSecure(GameConfiguration.getInstance().getString("site.path").startsWith("https://"));
    }

    /**
     * The client's IP address in the game server's format. Proxy headers (X-Real-IP, else the last
     * X-Forwarded-For entry) are only used when the connection comes from an address in trusted.proxies,
     * everyone else could fake them (duckHTTPD's getIpAddress always trusts them).
     *
     * @param webConnection the connection
     * @return the IP address
     */
    public static String getIpAddress(WebConnection webConnection) {
        String ip = NettyPlayerNetwork.getIpAddress(webConnection.channel());
        String trusted = ServerConfiguration.getStringOrDefault("trusted.proxies", "");

        if (Arrays.stream(trusted.split(",")).map(String::trim).noneMatch(ip::equals)) {
            return ip;
        }

        var headers = webConnection.request().headers();
        String realIp = headers.get("X-Real-IP");

        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }

        String forwardedFor = headers.get("X-Forwarded-For");

        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.substring(forwardedFor.lastIndexOf(',') + 1).trim();
        }

        return ip;
    }

    /**
     * Log the request's IP for the user (users_ip_logs) if it is not the latest one, like the game login does.
     * Call before isBanned(): the server checks IP bans against the latest logged IP only.
     *
     * @param webConnection the connection
     * @param userId the user id
     */
    public static void logIpAddress(WebConnection webConnection, int userId) {
        String ip = getIpAddress(webConnection);

        if (!PlayerDao.getLatestIp(userId).equals(ip)) {
            PlayerDao.logIpAddress(userId, ip);
        }
    }

    /**
     * Whether the request is a POST (state-changing actions only accept POST).
     *
     * @param webConnection the connection
     * @return true, if POST
     */
    public static boolean isPost(WebConnection webConnection) {
        return HttpMethod.POST.equals(webConnection.request().method());
    }

    /**
     * Read a POST value exactly as sent. duckHTTPD's post() HTML-unescapes values ("&amp;" becomes "&"), which
     * would change passwords.
     *
     * @param webConnection the connection
     * @param key the form field
     * @return the value or an empty string
     */
    public static String getRawPost(WebConnection webConnection, String key) {
        List<String> values = new QueryStringDecoder(webConnection.getRequestContent(), false).parameters().get(key);
        return values == null || values.isEmpty() ? "" : values.get(0);
    }
}
