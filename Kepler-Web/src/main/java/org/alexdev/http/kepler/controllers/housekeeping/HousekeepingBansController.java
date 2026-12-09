package org.alexdev.http.kepler.controllers.housekeeping;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.dao.HousekeepingDao;
import org.alexdev.http.kepler.util.RconUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.ban.BanType;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.player.PlayerRank;
import org.alexdev.kepler.server.rcon.messages.RconHeader;
import org.alexdev.kepler.util.DateUtil;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.alexdev.http.kepler.controllers.housekeeping.HousekeepingController.*;

/**
 * Bans (users_bans: ban_type, banned_value, message, banned_until as unix time; the same table the game server and
 * the website login check). A banned user is logged out of the hotel over RCON.
 */
public class HousekeepingBansController {
    private static final int MAX_BAN_HOURS = 100000; // same limit as the in-game moderation tool

    /**
     * GET ?page=&username= (prefills the ban form)
     */
    public static void bans(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/users_bans", "bans");

        if (template == null) {
            return;
        }

        int page = Math.max(0, intParam(webConnection, "page"));
        List<Map<String, Object>> bans = HousekeepingDao.getActiveBans(page);

        template.set("bans", bans.subList(0, Math.min(bans.size(), HousekeepingDao.PAGE_SIZE)));
        template.set("hasNext", bans.size() > HousekeepingDao.PAGE_SIZE);
        template.set("page", page);
        template.set("username", StringUtils.defaultString(webConnection.get().getString("username")));
        render(webConnection, template, "Bans");
    }

    /**
     * POST username, hours, reason, ip (optional "true": also ban the user's last IP address)
     */
    public static void ban(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/users_bans", "bans");

        if (template == null) {
            return;
        }

        if (SessionUtil.isPost(webConnection)) {
            banUser(webConnection, template);
        }

        webConnection.redirect(PATH + "/bans");
    }

    private static void banUser(WebConnection webConnection, Template template) {
        PlayerDetails staff = ((Access) template.get("hk")).getUser();
        String username = post(webConnection, "username");
        String reason = post(webConnection, "reason");
        int hours = NumberUtils.toInt(post(webConnection, "hours"), 0);
        PlayerDetails target = username.isEmpty() || username.length() > 255 ? null : PlayerDao.getDetails(username);

        if (target == null) {
            alert(webConnection, "danger", "Could not find user: " + username);
            return;
        }

        if (target.getRank().getRankId() >= staff.getRank().getRankId()) {
            alert(webConnection, "danger", "You cannot ban someone that has an equal or higher rank than you");
            return;
        }

        if (hours < 1 || hours > MAX_BAN_HOURS) {
            alert(webConnection, "danger", "The ban length must be 1 to " + MAX_BAN_HOURS + " hours");
            return;
        }

        if (reason.isEmpty() || reason.length() > 255) {
            alert(webConnection, "danger", "Enter a reason (at most 255 characters)");
            return;
        }

        // like the in-game moderation tool: a moderator cannot shorten or replace an existing ban
        if (target.isBanned() != null && !isAdmin(staff)) {
            alert(webConnection, "danger", "User is already banned!");
            return;
        }

        String ip = "true".equals(post(webConnection, "ip")) ? PlayerDao.getLatestIp(target.getId()) : "-";

        // an IP ban blocks every account whose latest IP it is: never staff of equal or higher rank (or yourself)
        if (!ip.equals("-") && HousekeepingDao.highestRankOnLatestIp(ip) >= staff.getRank().getRankId()) {
            alert(webConnection, "danger", "The IP cannot be banned: a user with an equal or higher rank than you uses it");
            return;
        }

        long bannedUntil = DateUtil.getCurrentTimeSeconds() + TimeUnit.HOURS.toSeconds(hours);
        HousekeepingDao.ban(BanType.USER_ID, String.valueOf(target.getId()), bannedUntil, reason);
        String notes = hours + " hours";

        if (!ip.equals("-")) {
            HousekeepingDao.ban(BanType.IP_ADDRESS, ip, bannedUntil, reason);
            notes += ", IP " + ip;
        }

        RconUtil.sendCommand(RconHeader.DISCONNECT_USER, Map.of("userId", target.getId()));
        log(template, "ban_user", target.getId(), reason, notes);
        alert(webConnection, "success", "The user " + target.getName() + " has been banned for " + notes);
    }

    private static boolean isAdmin(PlayerDetails staff) {
        return staff.getRank().getRankId() >= PlayerRank.ADMINISTRATOR.getRankId();
    }

    /**
     * POST type (USER_ID, IP_ADDRESS, MACHINE_ID), value
     */
    public static void unban(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/users_bans", "bans");

        if (template == null) {
            return;
        }

        if (SessionUtil.isPost(webConnection)) {
            BanType type = switch (post(webConnection, "type")) {
                case "IP_ADDRESS" -> BanType.IP_ADDRESS;
                case "MACHINE_ID" -> BanType.MACHINE_ID;
                default -> BanType.USER_ID;
            };
            String value = post(webConnection, "value");
            PlayerDetails staff = ((Access) template.get("hk")).getUser();
            PlayerDetails target = type == BanType.USER_ID ? PlayerDao.getDetails(NumberUtils.toInt(value, -1)) : null;

            if (target != null && target.getRank().getRankId() >= staff.getRank().getRankId()) {
                alert(webConnection, "danger", "You cannot unban someone that has an equal or higher rank than you");
            } else if (HousekeepingDao.unban(type, value)) {
                log(template, "housekeeping", type == BanType.USER_ID ? NumberUtils.toInt(value, -1) : -1, "Removed ban", type + " " + value);
                alert(webConnection, "success", "The ban was removed");
            } else {
                alert(webConnection, "danger", "The ban does not exist");
            }
        }

        webConnection.redirect(PATH + "/bans");
    }
}
