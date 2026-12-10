package org.alexdev.http.kepler.controllers.housekeeping;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.dao.HousekeepingDao;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.apache.commons.lang3.StringUtils;

import static org.alexdev.http.kepler.controllers.housekeeping.HousekeepingController.*;

/**
 * Read-only lookup in users_transactions (written by the game server: catalogue purchases, gifts, vouchers, credit
 * furni exchange; and by the website: sticker store, group purchase, housekeeping credits).
 */
public class HousekeepingTransactionsController {
    /**
     * GET ?query=<username or user id>: transactions of the last month
     */
    public static void search(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/transaction_lookup", "transactions");

        if (template == null) {
            return;
        }

        String query = StringUtils.defaultString(webConnection.get().getString("query")).trim();

        if (!query.isEmpty() && query.length() <= 255) {
            PlayerDetails player = PlayerDao.getDetails(query);

            if (player == null && StringUtils.isNumeric(query) && query.length() < 10) {
                player = PlayerDao.getDetails(Integer.parseInt(query));
            }

            if (player == null) {
                template.set("notFound", true);
            } else {
                template.set("player", player);
                template.set("transactions", HousekeepingDao.getTransactions(player.getId()));
            }
        }

        template.set("query", query);
        render(webConnection, template, "Transaction Lookup");
    }

    /**
     * GET ?id=<item id>: every transaction that contains the item
     */
    public static void trackItem(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/transaction_lookup", "transactions");

        if (template == null) {
            return;
        }

        int itemId = intParam(webConnection, "id");

        if (itemId > 0) {
            template.set("itemId", itemId);
            template.set("transactions", HousekeepingDao.getTransactionsByItem(itemId));
        }

        render(webConnection, template, "Transaction Lookup");
    }
}
