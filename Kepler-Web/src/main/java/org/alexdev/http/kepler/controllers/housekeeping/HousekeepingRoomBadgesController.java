package org.alexdev.http.kepler.controllers.housekeeping;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.dao.HousekeepingDao;
import org.alexdev.http.kepler.util.RconUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.server.rcon.messages.RconHeader;

import java.util.Map;
import java.util.regex.Pattern;

import static org.alexdev.http.kepler.controllers.housekeeping.HousekeepingController.*;

/**
 * Room entry badges (rooms_entry_badges): entering room room_id gives the badge. The game server reloads them over
 * RCON (refreshroombadges).
 */
public class HousekeepingRoomBadgesController {
    private static final Pattern BADGE = Pattern.compile("[A-Za-z0-9_]{1,15}"); // rooms_entry_badges.badge is varchar(15)

    public static void badges(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/room_badges", "room_badges");

        if (template == null) {
            return;
        }

        template.set("roomBadges", HousekeepingDao.getRoomBadges());
        render(webConnection, template, "Room Badges");
    }

    /**
     * POST roomid, badge
     */
    public static void create(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/room_badges", "room_badges");

        if (template == null) {
            return;
        }

        int roomId = intParam(webConnection, "roomid");
        String badge = post(webConnection, "badge");

        if (!SessionUtil.isPost(webConnection)) {
            // nothing to do
        } else if (!HousekeepingDao.roomExists(roomId)) {
            alert(webConnection, "danger", "The room does not exist");
        } else if (!BADGE.matcher(badge).matches()) {
            alert(webConnection, "danger", "The badge code must be 1 to 15 letters, numbers or _");
        } else {
            HousekeepingDao.addRoomBadge(roomId, badge);
            changed(webConnection, template, "Added room badge " + badge + " to room " + roomId, "Successfully created the room entry badge");
        }

        webConnection.redirect(PATH + "/room_badges");
    }

    /**
     * POST roomid, badge
     */
    public static void delete(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/room_badges", "room_badges");

        if (template == null) {
            return;
        }

        if (SessionUtil.isPost(webConnection)) {
            int roomId = intParam(webConnection, "roomid");
            String badge = post(webConnection, "badge");

            if (HousekeepingDao.deleteRoomBadge(roomId, badge)) {
                changed(webConnection, template, "Removed room badge " + badge + " from room " + roomId, "Successfully deleted the badge");
            } else {
                alert(webConnection, "danger", "The room badge does not exist");
            }
        }

        webConnection.redirect(PATH + "/room_badges");
    }

    private static void changed(WebConnection webConnection, Template template, String logMessage, String alertMessage) {
        RconUtil.sendCommand(RconHeader.REFRESH_ROOM_BADGES, Map.of());
        log(template, "housekeeping", -1, logMessage, "");
        alert(webConnection, "success", alertMessage);
    }
}
