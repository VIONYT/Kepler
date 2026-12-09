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
 * Room advertisements (rooms_ads): the v14 client shows image + click URL of a random enabled ad of the room
 * (GETROOMAD). Loading-screen ads (is_loading_ad) do not exist in v14 and are not offered. The game server reloads
 * the ads over RCON (refreshads).
 */
public class HousekeepingAdsController {
    // The ad is sent to the client as "<image>TAB<url>": no control characters
    private static final Pattern URL = Pattern.compile("https?://[^\\s\"'<>]{1,240}");

    public static void roomAds(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/room_ads", "room_ads");

        if (template == null) {
            return;
        }

        template.set("roomAds", HousekeepingDao.getRoomAds());
        render(webConnection, template, "Room Advertisements");
    }

    /**
     * POST roomid, image, url, enabled
     */
    public static void create(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/room_ads", "room_ads");

        if (template == null) {
            return;
        }

        if (SessionUtil.isPost(webConnection) && isValid(webConnection)) {
            HousekeepingDao.createRoomAd(intParam(webConnection, "roomid"), post(webConnection, "image"), post(webConnection, "url"),
                    "true".equals(post(webConnection, "enabled")));
            changed(webConnection, template, "Created room ad for room " + intParam(webConnection, "roomid"), "Room ad has been created");
        }

        webConnection.redirect(PATH + "/room_ads");
    }

    /**
     * POST id, roomid, image, url, enabled
     */
    public static void save(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/room_ads", "room_ads");

        if (template == null) {
            return;
        }

        if (SessionUtil.isPost(webConnection) && isValid(webConnection)) {
            int id = intParam(webConnection, "id");

            if (HousekeepingDao.saveRoomAd(id, intParam(webConnection, "roomid"), post(webConnection, "image"), post(webConnection, "url"),
                    "true".equals(post(webConnection, "enabled")))) {
                changed(webConnection, template, "Edited room ad " + id, "Room ad has been saved");
            } else {
                alert(webConnection, "danger", "The room ad does not exist");
            }
        }

        webConnection.redirect(PATH + "/room_ads");
    }

    /**
     * POST id
     */
    public static void delete(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/room_ads", "room_ads");

        if (template == null) {
            return;
        }

        if (SessionUtil.isPost(webConnection)) {
            int id = intParam(webConnection, "id");

            if (HousekeepingDao.deleteRoomAd(id)) {
                changed(webConnection, template, "Deleted room ad " + id, "Room ad has been deleted");
            } else {
                alert(webConnection, "danger", "The room ad does not exist");
            }
        }

        webConnection.redirect(PATH + "/room_ads");
    }

    private static boolean isValid(WebConnection webConnection) {
        String url = post(webConnection, "url");

        if (!HousekeepingDao.roomExists(intParam(webConnection, "roomid"))) {
            alert(webConnection, "danger", "The room does not exist");
        } else if (!URL.matcher(post(webConnection, "image")).matches() || (!url.isEmpty() && !URL.matcher(url).matches())) {
            alert(webConnection, "danger", "Image and link must be http(s) URLs without spaces or quotes (link may be empty)");
        } else {
            return true;
        }

        return false;
    }

    private static void changed(WebConnection webConnection, Template template, String logMessage, String alertMessage) {
        RconUtil.sendCommand(RconHeader.REFRESH_ADS, Map.of());
        log(template, "housekeeping", -1, logMessage, "");
        alert(webConnection, "success", alertMessage);
    }
}
