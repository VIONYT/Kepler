package org.alexdev.http.kepler.util;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.dao.HomesDao;
import org.alexdev.http.kepler.game.homes.HomeProfile;
import org.alexdev.http.kepler.game.homes.Widget;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.player.PlayerRank;

/**
 * Shared checks of the home, widget and web store endpoints. They answer with an empty body when the check fails
 * (the habbo home scripts insert the response as HTML).
 */
public class HomeUtil {
    /**
     * Placed stickers, notes and widgets per home.
     */
    public static int getStickerLimit(PlayerDetails user) {
        return user.hasClubSubscription() ? 350 : 200;
    }

    /**
     * Staff may see hidden homes (profile_visible = 0, banned owners), see {@link #isHomeVisible}.
     */
    public static boolean isStaff(PlayerDetails user) {
        return user != null && user.getRank().getRankId() >= PlayerRank.MODERATOR.getRankId();
    }

    /**
     * Whether the viewer may see the widget's data: it is placed and the owner's home is visible (group page: the group exists).
     */
    public static boolean isVisible(Widget widget, PlayerDetails viewer) {
        if (widget == null || !widget.isPlaced()) {
            return false;
        }

        if (widget.getGroupId() > 0) {
            return GroupsDao.get(widget.getGroupId()) != null;
        }

        PlayerDetails owner = PlayerDao.getDetails(widget.getUserId());
        return isHomeVisible(owner, owner == null ? null : HomesDao.getProfile(owner.getId()), viewer);
    }

    /**
     * Whether the viewer may see a user's home, its widgets and avatar info: staff and the owner always, everyone else
     * only if the profile is visible (profile_visible = 1) and the owner is not banned.
     */
    public static boolean isHomeVisible(PlayerDetails owner, HomeProfile profile, PlayerDetails viewer) {
        if (owner == null || profile == null) {
            return false;
        }

        if (isStaff(viewer) || (viewer != null && viewer.getId() == owner.getId())) {
            return true;
        }

        return profile.visible() && owner.isBanned() == null;
    }

    /**
     * The logged in user, or null for guests (nothing is sent).
     */
    public static PlayerDetails getViewer(WebConnection webConnection) {
        return webConnection.session().getBoolean(SessionUtil.LOGGED_IN)
                ? PlayerDao.getDetails(webConnection.session().getInt(SessionUtil.USER_ID)) : null;
    }

    /**
     * The logged in, not banned user, or null (an empty response was sent).
     */
    public static PlayerDetails getUser(WebConnection webConnection) {
        PlayerDetails user = getViewer(webConnection);

        if (user == null || user.isBanned() != null) {
            webConnection.send("");
            return null;
        }

        return user;
    }

    /**
     * Like {@link #getUser} for state-changing requests: POST only.
     */
    public static PlayerDetails getPostUser(WebConnection webConnection) {
        if (!SessionUtil.isPost(webConnection)) {
            webConnection.send("");
            return null;
        }

        return getUser(webConnection);
    }

    /**
     * Like {@link #getPostUser}, the user must also be editing their home (homes_edit_sessions, 30 minutes).
     */
    public static PlayerDetails getEditor(WebConnection webConnection) {
        PlayerDetails user = getPostUser(webConnection);

        if (user != null && !HomesDao.hasEditSession(user.getId())) {
            webConnection.send("");
            return null;
        }

        return user;
    }

    /**
     * A request value from the POST body or the query string, never null.
     */
    public static String param(WebConnection webConnection, String key) {
        String value = webConnection.post().contains(key) ? webConnection.post().getString(key) : webConnection.get().getString(key);
        return value == null ? "" : value;
    }

    /**
     * A number from the POST body or the query string, 0 if missing or not a number.
     */
    public static int intParam(WebConnection webConnection, String key) {
        try {
            return Integer.parseInt(param(webConnection, key).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
