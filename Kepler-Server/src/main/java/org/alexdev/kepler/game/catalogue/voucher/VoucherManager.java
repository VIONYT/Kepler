package org.alexdev.kepler.game.catalogue.voucher;

import org.alexdev.kepler.dao.mysql.AchievementDao;
import org.alexdev.kepler.dao.mysql.CurrencyDao;
import org.alexdev.kepler.dao.mysql.TransactionDao;
import org.alexdev.kepler.dao.mysql.VoucherDao;
import org.alexdev.kepler.game.catalogue.CatalogueItem;
import org.alexdev.kepler.game.catalogue.CatalogueManager;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.purse.Voucher;
import org.alexdev.kepler.log.Log;
import org.alexdev.kepler.util.DateUtil;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class VoucherManager {
    private static VoucherManager instance;

    /**
     * Redeem a voucher from the in-game purse (the only redeem mode the v14 client has).
     *
     * @param player the player redeeming
     * @param voucherCode the voucher code
     * @param redeemedItems filled with the catalogue items given
     * @param redeemedCredits set to the credits given
     * @return the redeem status
     */
    public VoucherRedeemStatus redeem(Player player, String voucherCode, List<CatalogueItem> redeemedItems, AtomicInteger redeemedCredits) throws SQLException {
        int userId = player.getDetails().getId();
        Voucher voucher = VoucherDao.getVoucher(voucherCode, userId);

        //No voucher was found
        if (voucher == null) {
            return VoucherRedeemStatus.FAILURE;
        }

        // shortcut: v14 has no online-time statistic, so "new" means registered today (calendar day)
        if (!voucher.isAllowNewUsers() && AchievementDao.getRegistrationDays(userId) < 1) {
            return VoucherRedeemStatus.FAILURE_NEW_ACCOUNT;
        }

        for (String saleCode : voucher.getItems()) {
            var catalogueItem = CatalogueManager.getInstance().getCatalogueItem(saleCode);

            if (catalogueItem == null) {
                Log.getErrorLogger().error("Could not redeem voucher " + voucherCode + " with sale code: " + saleCode);
                continue;
            }

            redeemedItems.add(catalogueItem);
        }

        // The claim (history row, single-use deletion and credits in one transaction) runs only after every check;
        // false means this user (e.g. on the website) or, single-use, someone else redeemed it at the same moment
        if (!VoucherDao.claimVoucher(voucherCode, userId, voucher, redeemedItems)) {
            redeemedItems.clear();
            return VoucherRedeemStatus.FAILURE;
        }

        // Items are created after the claim and outside its transaction: a crash in between loses them, never doubles them
        for (CatalogueItem catalogueItem : redeemedItems) {
            CatalogueManager.getInstance().purchase(player, catalogueItem, "", null, DateUtil.getCurrentTimeSeconds());
        }

        if (voucher.getCredits() > 0) {
            player.getDetails().setCredits(CurrencyDao.getCredits(userId));
            redeemedCredits.set(voucher.getCredits());

            TransactionDao.createTransaction(userId, "0", "0", 1,
                    "Voucher " + voucherCode + " redeemed for " + voucher.getCredits() + " credits", voucher.getCredits(), 0, true);
        }

        return VoucherRedeemStatus.SUCCESS;
    }

    /**
     * Get the {@link VoucherManager} instance
     *
     * @return the voucher manager instance
     */
    public static VoucherManager getInstance() {
        if (instance == null) {
            instance = new VoucherManager();
        }

        return instance;
    }
}
