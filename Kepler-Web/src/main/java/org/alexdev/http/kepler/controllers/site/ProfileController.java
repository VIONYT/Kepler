package org.alexdev.http.kepler.controllers.site;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.controllers.housekeeping.HousekeepingController;
import org.alexdev.http.kepler.dao.AccountDao;
import org.alexdev.http.kepler.dao.SiteDao;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.http.kepler.util.RconUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.player.PlayerManager;
import org.alexdev.kepler.server.rcon.messages.RconHeader;
import org.alexdev.kepler.util.DateUtil;
import org.alexdev.kepler.util.StringUtil;
import org.apache.commons.validator.routines.EmailValidator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Account settings (/profile): preferences + motto, email, password, friend management, trade setting; the motto
 * habblet on /me. Clothes are changed in the hotel (the v14 client has the figure editor, the Havana flash editor and
 * the wardrobe are not ported).
 */
public class ProfileController {
    public static final int MOTTO_LENGTH = 32;
    private static final int MAX_EMAIL_LENGTH = 48;
    private static final int[] PAGE_SIZES = { 30, 50, 100 };

    /**
     * GET /profile?tab=2 preferences (default), 3 email, 4 password, 5 friend management, 6 trade.
     */
    public static void profile(WebConnection webConnection) {
        int tab = HomeUtil.intParam(webConnection, "tab");
        show(webConnection, tab < 3 || tab > 6 ? 2 : tab, null, null);
    }

    private static void show(WebConnection webConnection, int tab, String message, String colour) {
        var template = webConnection.template("profile/settings");
        PlayerDetails user = SessionUtil.getUser(webConnection, template);

        if (user == null) {
            return;
        }

        webConnection.session().set("page", "me");
        Map<String, Object> settings = AccountDao.getSettings(user.getId());
        long tradeBan = ((Number) settings.getOrDefault("trade_ban_expiration", 0)).longValue();

        template.set("tab", tab);
        template.set("formMessage", message);
        template.set("formColour", colour);
        template.set("mottoLength", MOTTO_LENGTH);
        template.set("email", settings.get("email"));
        template.set("profileVisible", isTrue(settings.get("profile_visible")));
        template.set("tradeEnabled", isTrue(settings.get("trade_enabled")));
        template.set("tradeBanned", tradeBan > DateUtil.getCurrentTimeSeconds());
        template.set("tradeBanExpiry", DateUtil.getDateAsString(tradeBan));

        if (tab == 5) {
            appendFriends(template, user, 1, PAGE_SIZES[0], "");
        }

        template.render();
    }

    /**
     * POST /profile/profileupdate: motto and preferences, sent to the hotel at once (RCON refresh_settings for the
     * preferences, refresh_looks for the motto).
     */
    public static void profileUpdate(WebConnection webConnection) {
        PlayerDetails user = postUser(webConnection);

        if (user == null) {
            return;
        }

        String motto = cleanMotto(webConnection.post().getString("motto"));

        AccountDao.savePreferences(user.getId(), motto,
                !"NOBODY".equals(webConnection.post().getString("visibility")),
                !"false".equals(webConnection.post().getString("showOnlineStatus")),
                !"false".equals(webConnection.post().getString("wordFilterSetting")),
                "true".equals(webConnection.post().getString("allowFriendRequests")),
                !"false".equals(webConnection.post().getString("followFriendSetting")));

        RconUtil.sendCommand(RconHeader.REFRESH_SETTINGS, Map.of("userId", user.getId()));

        if (!motto.equals(user.getMotto())) {
            RconUtil.sendCommand(RconHeader.REFRESH_LOOKS, Map.of("userId", user.getId()));
        }

        show(webConnection, 2, "Account settings updated successfully.", "green");
    }

    /**
     * POST /profile/emailupdate: new email address, needs the current password.
     */
    public static void emailUpdate(WebConnection webConnection) {
        PlayerDetails user = postUser(webConnection);

        if (user == null) {
            return;
        }

        String email = webConnection.post().getString("email").trim();
        String error = checkPassword(webConnection, user, SessionUtil.getRawPost(webConnection, "password"));

        if (error == null) {
            String current = String.valueOf(AccountDao.getSettings(user.getId()).get("email"));

            if (email.length() > MAX_EMAIL_LENGTH || !EmailValidator.getInstance().isValid(email)) {
                error = "The email you entered is invalid";
            } else if (!email.equalsIgnoreCase(current) && SiteDao.emailExists(email)) {
                error = "The email entered is already used by someone else.";
            }
        }

        if (error != null) {
            show(webConnection, 3, error, "red");
            return;
        }

        PlayerDao.saveEmail(user.getId(), email);
        show(webConnection, 3, "Your email has been changed successfully.", "green");
    }

    /**
     * POST /profile/passwordupdate: new password (registration rules), needs the current password. The session gets
     * a new id afterwards.
     */
    public static void passwordUpdate(WebConnection webConnection) {
        PlayerDetails user = postUser(webConnection);

        if (user == null) {
            return;
        }

        String newPassword = SessionUtil.getRawPost(webConnection, "newpassword");
        String error = checkPassword(webConnection, user, SessionUtil.getRawPost(webConnection, "currentpassword"));

        if (error == null) {
            error = RegisterController.getPasswordError(user.getName(), newPassword, SessionUtil.getRawPost(webConnection, "newpasswordconfirm"));
        }

        if (error != null) {
            show(webConnection, 4, error, "red");
            return;
        }

        PlayerDao.savePassword(user.getId(), PlayerManager.getInstance().createPassword(newPassword));
        SessionUtil.login(webConnection, user.getId());
        show(webConnection, 4, "Your password has been changed successfully.", "green");
    }

    /**
     * POST /profile/securitysettingupdate: trade on/off (users.trade_enabled, the game server reads it live).
     */
    public static void tradeUpdate(WebConnection webConnection) {
        PlayerDetails user = postUser(webConnection);

        if (user == null) {
            return;
        }

        String error = checkPassword(webConnection, user, SessionUtil.getRawPost(webConnection, "password"));

        if (error != null) {
            show(webConnection, 6, error, "red");
            return;
        }

        AccountDao.saveTradeEnabled(user.getId(), "true".equals(webConnection.post().getString("tradingsetting")));
        show(webConnection, 6, "Your trade settings have been saved.", "green");
    }

    /**
     * POST /habblet/ajax/updatemotto (motto box on /me): saves the motto and returns it as escaped text.
     */
    public static void updateMotto(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        String motto = cleanMotto(webConnection.post().getString("motto"));

        if (!motto.equals(user.getMotto())) {
            AccountDao.saveMotto(user.getId(), motto);
            RconUtil.sendCommand(RconHeader.REFRESH_LOOKS, Map.of("userId", user.getId()));
        }

        webConnection.send(motto.isBlank() ? "Click to enter your motto/ status" : HtmlUtil.escape(motto));
    }

    /**
     * GET/POST /friendmanagement/ajax/viewcategory (pageNumber, pageSize, searchString): one page of the friend list.
     */
    public static void viewFriends(WebConnection webConnection) {
        var template = webConnection.template("profile/profile_widgets/friend_view_category");
        PlayerDetails user = ajaxUser(webConnection, template);

        if (user == null) {
            return;
        }

        int pageSize = HomeUtil.intParam(webConnection, "pageSize");
        String search = HomeUtil.param(webConnection, "searchString").trim();

        appendFriends(template, user, HomeUtil.intParam(webConnection, "pageNumber"), pageSize,
                search.length() > 32 ? search.substring(0, 32) : search);
        template.render();
    }

    /**
     * POST /friendmanagement/ajax/deletefriends (friendList[] and/or friendId): removes the friendships in both row
     * directions and tells the game server (RCON remove_friend) to update online consoles.
     */
    public static void deleteFriends(WebConnection webConnection) {
        var template = webConnection.template("profile/profile_widgets/friend_view_category");
        PlayerDetails user = ajaxUser(webConnection, template);

        if (user == null) {
            return;
        }

        if (!SessionUtil.isPost(webConnection)) {
            webConnection.send("");
            return;
        }

        List<String> ids = new ArrayList<>(HousekeepingController.postAll(webConnection, "friendList[]"));
        ids.addAll(HousekeepingController.postAll(webConnection, "friendId"));

        for (String id : ids.subList(0, Math.min(ids.size(), 100))) {
            int friendId;

            try {
                friendId = Integer.parseInt(id.trim());
            } catch (NumberFormatException e) {
                continue;
            }

            if (AccountDao.removeFriend(user.getId(), friendId)) {
                RconUtil.sendCommand(RconHeader.REMOVE_FRIEND, Map.of("userId", user.getId(), "friendId", friendId));
            }
        }

        // Plain form post without the friend management JS
        if (webConnection.request().headers().get("X-Requested-With") == null) {
            webConnection.redirect("/profile?tab=5");
            return;
        }

        appendFriends(template, user, 1, PAGE_SIZES[0], "");
        template.render();
    }

    private static void appendFriends(Template template, PlayerDetails user, int page, int pageSize, String search) {
        if (pageSize != 50 && pageSize != 100) {
            pageSize = PAGE_SIZES[0];
        }

        int pages = Math.max(1, (AccountDao.countFriends(user.getId(), search) + pageSize - 1) / pageSize);
        page = Math.min(Math.max(page, 1), pages);

        List<Map<String, Object>> friends = AccountDao.getFriends(user.getId(), search, pageSize, (page - 1) * pageSize);

        for (var friend : friends) {
            long lastOnline = ((Number) friend.get("lastOnline")).longValue();
            friend.put("lastLogin", lastOnline > 0 ? DateUtil.getDateAsString(lastOnline) : "never");
        }

        template.set("friends", friends);
        template.set("currentPage", page);
        template.set("pages", pages);
        template.set("pageLimit", pageSize);
    }

    /**
     * The motto as the game server stores it: protocol characters removed, at most {@link #MOTTO_LENGTH} characters.
     */
    static String cleanMotto(String motto) {
        motto = StringUtil.filterInput(motto == null ? "" : motto, true).replace((char) 0, ' ').trim();
        return motto.length() > MOTTO_LENGTH ? motto.substring(0, MOTTO_LENGTH) : motto;
    }

    /**
     * Current password check with the login throttle (5 failures per account and IP in 15 minutes).
     *
     * @return null if correct, else the error message
     */
    private static String checkPassword(WebConnection webConnection, PlayerDetails user, String password) {
        if (password.isEmpty()) {
            return "Please enter your current password";
        }

        String error = AccountController.authenticate(new PlayerDetails(), user.getName(), password, SessionUtil.getIpAddress(webConnection));
        return error == null ? null : error.startsWith("Too many") ? error : "Your current password is invalid";
    }

    private static boolean isTrue(Object tinyint) {
        return Boolean.TRUE.equals(tinyint) || (tinyint instanceof Number n && n.intValue() != 0);
    }

    private static PlayerDetails postUser(WebConnection webConnection) {
        if (!SessionUtil.isPost(webConnection)) {
            webConnection.redirect("/profile");
            return null;
        }

        return SessionUtil.getUser(webConnection, webConnection.template("profile/settings"));
    }

    /**
     * Logged in, not banned user for ajax fragments; sends an empty body otherwise.
     */
    private static PlayerDetails ajaxUser(WebConnection webConnection, Template template) {
        PlayerDetails user = (PlayerDetails) template.get("playerDetails");

        if (user == null || user.isBanned() != null) {
            webConnection.send("");
            return null;
        }

        return user;
    }
}
