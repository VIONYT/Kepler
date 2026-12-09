package org.alexdev.http.kepler.controllers.housekeeping;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.dao.HousekeepingDao;
import org.alexdev.http.kepler.util.RconUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.dao.mysql.TransactionDao;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.player.PlayerRank;
import org.alexdev.kepler.server.rcon.messages.RconHeader;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.alexdev.http.kepler.controllers.housekeeping.HousekeepingController.*;

/**
 * Search users and edit them (motto, email, rank, give credits). Only users with a lower rank than the staff member
 * can be edited, and nobody can give a rank as high as their own.
 */
public class HousekeepingUsersController {
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]{1,64}@[^@\\s]{1,190}\\.[^@\\s]{1,63}");

    /**
     * GET ?field=username|id|email&query=...
     */
    public static void search(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/users_search", "users");

        if (template == null) {
            return;
        }

        String field = StringUtils.defaultString(webConnection.get().getString("field"));
        String query = StringUtils.defaultString(webConnection.get().getString("query")).trim();

        if (!query.isEmpty() && query.length() <= 256 && (!field.equals("id") || StringUtils.isNumeric(query))) {
            template.set("players", HousekeepingDao.searchPlayers(field, query));
        }

        template.set("field", field);
        template.set("query", query);
        render(webConnection, template, "Search Users");
    }

    /**
     * GET ?id=: edit form. POST id, action=save (motto, email, rank) or action=credits (amount).
     */
    public static void edit(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/users_edit", "users");

        if (template == null) {
            return;
        }

        PlayerDetails staff = ((Access) template.get("hk")).getUser();
        PlayerDetails player = PlayerDao.getDetails(intParam(webConnection, "id"));

        if (player == null) {
            alert(webConnection, "danger", "The user does not exist");
            webConnection.redirect(PATH + "/users/search");
            return;
        }

        boolean editable = staff.getRank().getRankId() > player.getRank().getRankId();

        if (SessionUtil.isPost(webConnection)) {
            if (!editable) {
                alert(webConnection, "danger", "You cannot edit someone that has an equal or higher rank than you");
            } else if ("credits".equals(post(webConnection, "action"))) {
                giveCredits(webConnection, template, player);
            } else {
                save(webConnection, template, staff, player);
            }

            webConnection.redirect(PATH + "/users/edit?id=" + player.getId());
            return;
        }

        template.set("player", player);
        template.set("email", HousekeepingDao.getEmail(player.getId()));
        template.set("editable", editable);
        template.set("ranks", List.of(PlayerRank.values()).subList(1, staff.getRank().getRankId())); // below the own rank
        render(webConnection, template, "Edit User");
    }

    private static void giveCredits(WebConnection webConnection, Template template, PlayerDetails player) {
        int amount = NumberUtils.toInt(post(webConnection, "amount"), 0);

        if (amount == 0 || Math.abs(amount) > 1000000) {
            alert(webConnection, "danger", "Enter an amount from -1000000 to 1000000 (not 0)");
            return;
        }

        if (!HousekeepingDao.addCredits(player.getId(), amount)) {
            alert(webConnection, "danger", "The credits could not be changed (the balance cannot go below 0)");
            return;
        }

        TransactionDao.createTransaction(player.getId(), "0", "0", amount, "Housekeeping credits", amount, 0, false);
        RconUtil.sendCommand(RconHeader.REFRESH_CREDITS, Map.of("userId", player.getId()));
        log(template, "housekeeping", player.getId(), (amount > 0 ? "Gave " : "Took ") + Math.abs(amount) + " credits", "");
        alert(webConnection, "success", "The credits were changed by " + amount);
    }

    private static void save(WebConnection webConnection, Template template, PlayerDetails staff, PlayerDetails player) {
        String motto = post(webConnection, "motto");
        String email = post(webConnection, "email");
        int rank = NumberUtils.toInt(post(webConnection, "rank"), -1);

        if (motto.length() > 100) {
            alert(webConnection, "danger", "The motto can be at most 100 characters");
            return;
        }

        if (!EMAIL.matcher(email).matches()) {
            alert(webConnection, "danger", "The email entered is not valid");
            return;
        }

        if (rank < PlayerRank.NORMAL.getRankId() || rank >= staff.getRank().getRankId()) {
            alert(webConnection, "danger", "You can only give a rank below your own");
            return;
        }

        StringBuilder changes = new StringBuilder();

        if (!motto.equals(player.getMotto())) {
            changes.append("motto: ").append(player.getMotto()).append(" -> ").append(motto).append("; ");
            player.setMotto(motto);
            PlayerDao.saveMotto(player);

            // the game server keeps the motto in memory and would write the old one back on the next looks change
            RconUtil.sendCommand(RconHeader.REFRESH_LOOKS, Map.of("userId", player.getId()));
        }

        String oldEmail = HousekeepingDao.getEmail(player.getId());

        if (!email.equals(oldEmail)) {
            changes.append("email: ").append(oldEmail).append(" -> ").append(email).append("; ");
            PlayerDao.saveEmail(player.getId(), email);
        }

        if (rank != player.getRank().getRankId()) {
            changes.append("rank: ").append(player.getRank().getRankId()).append(" -> ").append(rank).append("; ");
            HousekeepingDao.setRank(player.getId(), rank);

            // the game server loads rank and fuserights at login: log the user out of the hotel
            RconUtil.sendCommand(RconHeader.DISCONNECT_USER, Map.of("userId", player.getId()));
        }

        if (!changes.isEmpty()) {
            log(template, "housekeeping", player.getId(), "Edited user " + player.getName(), changes.toString());
        }

        alert(webConnection, "success", "The user has been saved");
    }
}
