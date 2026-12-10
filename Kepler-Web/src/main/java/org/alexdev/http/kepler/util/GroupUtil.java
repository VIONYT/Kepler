package org.alexdev.http.kepler.util;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.game.groups.CmsGroup;
import org.alexdev.kepler.server.rcon.messages.RconHeader;

import java.util.Map;

/**
 * Shared helpers of the group pages: request parameters and the RCON messages that make the game server reload
 * groups (favourite group badge in rooms).
 */
public class GroupUtil {
    /**
     * The group of the groupId parameter (POST or query string), or null.
     */
    public static CmsGroup getGroup(WebConnection webConnection) {
        int groupId = HomeUtil.intParam(webConnection, "groupId");
        return groupId > 0 ? GroupsDao.get(groupId) : null;
    }

    /**
     * Membership, rank or favourite group of a user changed.
     */
    public static void refreshPermissions(int userId) {
        RconUtil.sendCommand(RconHeader.REFRESH_GROUP_PERMS, Map.of("userId", userId));
    }

    /**
     * Name, badge or members of a group changed.
     */
    public static void refreshGroup(int groupId) {
        RconUtil.sendCommand(RconHeader.REFRESH_GROUP, Map.of("groupId", groupId));
    }

    public static void groupDeleted(int groupId) {
        RconUtil.sendCommand(RconHeader.GROUP_DELETED, Map.of("groupId", groupId));
    }

    /**
     * A page number parameter: at least 1.
     */
    public static int page(String value) {
        try {
            return Math.max(1, Integer.parseInt(value));
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
