package org.alexdev.http.kepler.controllers.site;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.dao.AccountDao;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.http.kepler.util.RconUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.dao.mysql.AchievementDao;
import org.alexdev.kepler.dao.mysql.CurrencyDao;
import org.alexdev.kepler.dao.mysql.TransactionDao;
import org.alexdev.kepler.dao.mysql.VoucherDao;
import org.alexdev.kepler.game.club.ClubSubscription;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.server.rcon.messages.RconHeader;
import org.alexdev.kepler.util.DateUtil;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Credits pages: purse with voucher redeem, transaction history, Habbo Club (status + buying with credits) and the
 * collectables showroom. Pixels and the Havana collectables purchase are not ported (v14 has no pixels; collectables
 * are bought in the hotel catalogue).
 */
public class CreditsController {
    private static final Object VOUCHER_LOCK = new Object();
    private static final DateTimeFormatter MONTH_NAME = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH);

    /**
     * /credits: purse and ways to get credits. A POST (voucher form without JS) redeems the voucher.
     */
    public static void credits(WebConnection webConnection) {
        var template = webConnection.template("credits");
        webConnection.session().set("page", "credits");

        if (SessionUtil.isPost(webConnection)) {
            PlayerDetails user = SessionUtil.getUser(webConnection, template);

            if (user == null) {
                return;
            }

            redeem(webConnection, template, user);
            template.set("playerDetails", user);
        }

        template.render();
    }

    /**
     * POST /habblet/ajax/redeemvoucher (purse habblet, voucherCode).
     */
    public static void redeemVoucher(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        var template = webConnection.template("habblet/redeemvoucher");
        redeem(webConnection, template, user);
        template.set("playerDetails", user);
        template.render();
    }

    /**
     * Redeem a credit voucher like the in-game purse (VoucherManager): vouchers with furniture need the hotel, because
     * the web server cannot create items. Single-use vouchers are deleted only after every check.
     */
    private static void redeem(WebConnection webConnection, Template template, PlayerDetails user) {
        String code = webConnection.post().getString("voucherCode").trim();
        String result = "error";

        // shortcut: one lock for all web redeems so a user cannot redeem a multi-use voucher twice in parallel; the hotel
        // purse runs outside this lock (vouchers_history has no unique key), add one if that race matters
        synchronized (VOUCHER_LOCK) {
            var voucher = code.isEmpty() || code.length() > 100 ? null : VoucherDao.getVoucher(code, user.getId());

            if (voucher == null) {
                result = "error";
            } else if (!voucher.getItems().isEmpty()) {
                result = "items";
            } else if (!voucher.isAllowNewUsers() && AchievementDao.getRegistrationDays(user.getId()) < 1) {
                result = "too_new";
            } else if (voucher.isSingleUse() && !VoucherDao.deleteVoucher(code)) {
                result = "error";
            } else {
                VoucherDao.logVoucher(code, user.getId(), voucher.getCredits(), List.of());

                if (voucher.getCredits() > 0) {
                    CurrencyDao.increaseCredits(user, voucher.getCredits());
                    TransactionDao.createTransaction(user.getId(), "0", "0", 1,
                            "Voucher " + code + " redeemed for " + voucher.getCredits() + " credits", voucher.getCredits(), 0, true);
                    RconUtil.sendCommand(RconHeader.REFRESH_CREDITS, Map.of("userId", user.getId()));
                }

                result = "success";
                template.set("voucherCredits", voucher.getCredits());
            }
        }

        template.set("voucherResult", result);
    }

    /**
     * /credits/history?period=yyyy-MM-dd: the user's visible transactions of one month.
     */
    public static void history(WebConnection webConnection) {
        var template = webConnection.template("credits_history");
        PlayerDetails user = SessionUtil.getUser(webConnection, template);

        if (user == null) {
            return;
        }

        YearMonth now = YearMonth.now();
        YearMonth month = now;

        try {
            String period = webConnection.get().getString("period");

            if (period != null && period.length() >= 7) {
                month = YearMonth.parse(period.substring(0, 7));
            }
        } catch (DateTimeParseException ignored) {
            // invalid period: this month
        }

        if (month.isAfter(now) || month.getYear() < 2000) {
            month = now;
        }

        YearMonth previous = month.minusMonths(1);
        YearMonth next = month.plusMonths(1);

        webConnection.session().set("page", "credits");
        template.set("transactions", AccountDao.getTransactions(user.getId(), month.getYear(), month.getMonthValue()));
        template.set("canGoNext", month.isBefore(now));
        template.set("previousYear", previous.getYear());
        template.set("previousMonth", previous.format(MONTH_NAME));
        template.set("previousNumericalMonth", String.format("%02d", previous.getMonthValue()));
        template.set("futureYear", next.getYear());
        template.set("futureMonth", next.format(MONTH_NAME));
        template.set("futureNumericalMonth", String.format("%02d", next.getMonthValue()));
        template.set("currentYear", month.getYear());
        template.set("currentMonth", month.format(MONTH_NAME));
        template.render();
    }

    /**
     * /credits/club (credits navigation) and /club (my page navigation).
     */
    public static void club(WebConnection webConnection) {
        webConnection.session().set("page", webConnection.request().uri().startsWith("/credits") ? "credits" : "me");

        var template = webConnection.template("club");
        appendClub(template);
        template.render();
    }

    /**
     * POST /habboclub/habboclub_confirm (optionNumber 1-3): price dialog.
     */
    public static void clubConfirm(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        int option = HomeUtil.intParam(webConnection, "optionNumber");

        if (user == null) {
            return;
        }

        if (option < 1 || option > 3) {
            webConnection.send("");
            return;
        }

        var choice = ClubSubscription.getChoiceData(option);
        var template = webConnection.template("habblet/habboClubConfirm");
        template.set("clubCredits", choice.getKey());
        template.set("clubDays", choice.getValue());
        template.set("clubMonths", choice.getValue() / 31);
        template.set("clubType", option);
        template.render();
    }

    /**
     * POST /habboclub/habboclub_subscribe (optionNumber 1-3): buy Habbo Club with credits (same prices and day counts
     * as the hotel's SUBSCRIBE_CLUB). The game server reloads club and credits with RCON refresh_club; a first-time
     * member gets the club_sofa gift offered at the next login (ClubSubscription.isGiftDue).
     */
    public static void clubSubscribe(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        int option = HomeUtil.intParam(webConnection, "optionNumber");

        if (user == null) {
            return;
        }

        if (option < 1 || option > 3) {
            webConnection.send("");
            return;
        }

        var choice = ClubSubscription.getChoiceData(option);
        int credits = choice.getKey();
        int days = choice.getValue();
        var template = webConnection.template("habblet/habboClubSubscribe");

        // not while in the hotel (AccountDao.NOT_IN_HOTEL): the game server caches credits and club_expiration
        if (AccountDao.isInHotel(user.getId())) {
            template.set("subscribeMsg", "Please leave the hotel to buy " + GameConfiguration.getInstance().getString("site.name") + " Club here.");
        } else if (AccountDao.buyClub(user.getId(), credits, TimeUnit.DAYS.toSeconds(days))) {
            TransactionDao.createTransaction(user.getId(), "0", "0", 1, "Habbo Club: " + days + " days", credits, 0, true);
            RconUtil.sendCommand(RconHeader.REFRESH_CLUB, Map.of("userId", user.getId()));
            template.set("subscribeMsg", "Congratulations! You have successfully subscribed to " + GameConfiguration.getInstance().getString("site.name") + " Club.");
        } else {
            template.set("subscribeMsg", "You don't have enough credits to complete the subscription purchase.");
        }

        template.render();
    }

    /**
     * /habblet/ajax/habboclub_enddate: days left.
     */
    public static void clubEndDate(WebConnection webConnection) {
        var template = webConnection.template("habblet/habboClubEnddate");
        appendClub(template);
        template.render();
    }

    private static void appendClub(Template template) {
        for (int i = 1; i <= 3; i++) {
            var choice = ClubSubscription.getChoiceData(i);
            template.set("clubChoiceCredits" + i, choice.getKey());
            template.set("clubChoiceDays" + i, choice.getValue());
        }

        var user = (PlayerDetails) template.get("playerDetails");

        if (user != null && user.hasClubSubscription()) {
            long now = DateUtil.getCurrentTimeSeconds();
            template.set("hcDays", TimeUnit.SECONDS.toDays(user.getClubExpiration() - now));
            // like the game server's ClubSubscription.sendHcDays
            template.set("hcSinceMonths", user.getFirstClubSubscription() > 0 ? (now - user.getFirstClubSubscription()) / 60 / 60 / 24 / 31 : 0);
        }
    }

    /**
     * /credits/collectables: the active collectable of each catalogue_collectables row and its showroom (read-only,
     * the game server rotates them; buying is done in the hotel catalogue).
     */
    public static void collectables(WebConnection webConnection) {
        var template = webConnection.template("collectables");
        webConnection.session().set("page", "credits");

        List<Map<String, Object>> collectables = new ArrayList<>();

        for (var row : AccountDao.getCollectables()) {
            String[] sprites = String.valueOf(row.get("classNames")).split(",");
            int position = Math.floorMod(((Number) row.get("position")).intValue(), sprites.length);
            var item = AccountDao.getCatalogueItem(((Number) row.get("adminPage")).intValue(), sprites[position].trim());

            if (item == null) {
                continue; // like the game server: no matching item = no collectable
            }

            List<Map<String, Object>> showroom = new ArrayList<>();

            for (String sprite : sprites) {
                var definition = AccountDao.getDefinition(sprite.trim());

                if (definition != null) {
                    definition.put("sprite", sprite.trim());
                    showroom.add(definition);
                }
            }

            long expiry = ((Number) row.get("expiry")).longValue();
            item.put("sprite", sprites[position].trim());
            item.put("expiryDate", expiry > 0 ? DateUtil.getDateAsString(expiry) : "");
            item.put("showroom", showroom);
            collectables.add(item);
        }

        template.set("collectables", collectables);
        template.render();
    }
}
