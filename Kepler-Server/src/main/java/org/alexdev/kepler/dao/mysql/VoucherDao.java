package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.game.catalogue.CatalogueItem;
import org.alexdev.kepler.game.purse.Voucher;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class VoucherDao {
    private static final int DUPLICATE_KEY = 1062; // MariaDB ER_DUP_ENTRY

    /**
     * Gets a voucher the user has not redeemed yet. Does not consume it, see {@link #claimVoucher}.
     *
     * @param voucherCode the string voucher code to redeem
     * @return the voucher, or null if no voucher was found.
     */
    public static Voucher getVoucher(String voucherCode, int userId) {
        Voucher voucher = null;

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;
        ResultSet resultSet2 = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            
            //Get the voucher
            preparedStatement = Storage.getStorage().prepare("SELECT credits,is_single_use,allow_new_users FROM vouchers WHERE voucher_code = ? " +
                    "AND (expiry_date IS NULL OR (UNIX_TIMESTAMP() < UNIX_TIMESTAMP(expiry_date))) AND " +
                    "NOT EXISTS (SELECT vouchers_history.user_id FROM vouchers_history WHERE vouchers_history.user_id = ? AND vouchers_history.voucher_code = ?)", sqlConnection);
            preparedStatement.setString(1, voucherCode);
            preparedStatement.setInt(2, userId);
            preparedStatement.setString(3, voucherCode);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                voucher = new Voucher(resultSet.getInt("credits"), resultSet.getBoolean("is_single_use"), resultSet.getBoolean("allow_new_users"));

                //Get related voucher items
                preparedStatement = Storage.getStorage().prepare("SELECT catalogue_sale_code FROM vouchers_items INNER JOIN catalogue_items ON catalogue_items.sale_code = vouchers_items.catalogue_sale_code WHERE voucher_code = ?", sqlConnection);
                preparedStatement.setString(1, voucherCode);
                resultSet2 = preparedStatement.executeQuery();

                //Find all items
                while (resultSet2.next()) {
                    voucher.getItems().add(resultSet2.getString("catalogue_sale_code"));
                }
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);

            if (resultSet2 != null)
                Storage.closeSilently(resultSet2);

            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return voucher;
    }

    /**
     * Claim a voucher for a user in one transaction: single-use vouchers are deleted (only if this call deleted the
     * row), the vouchers_history row is inserted (unique per voucher and user, so a second redeem by the same user
     * fails) and the credits are added. Items are created by the caller after a successful claim.
     *
     * @param voucherCode the voucher code
     * @param userId the user redeeming
     * @param voucher the voucher from {@link #getVoucher(String, int)}
     * @param itemsRedeemed the catalogue items the caller will give (for the history)
     * @return true, if this call claimed the voucher; false if it was already redeemed (by this user or, single-use, by anyone)
     */
    public static boolean claimVoucher(String voucherCode, int userId, Voucher voucher, List<CatalogueItem> itemsRedeemed) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            sqlConnection.setAutoCommit(false);

            if (voucher.isSingleUse()) {
                preparedStatement = Storage.getStorage().prepare("DELETE FROM vouchers WHERE voucher_code = ?", sqlConnection);
                preparedStatement.setString(1, voucherCode);

                if (preparedStatement.executeUpdate() != 1) {
                    sqlConnection.rollback();
                    return false;
                }

                preparedStatement.close();
                preparedStatement = Storage.getStorage().prepare("DELETE FROM vouchers_items WHERE voucher_code = ?", sqlConnection);
                preparedStatement.setString(1, voucherCode);
                preparedStatement.executeUpdate();
                preparedStatement.close();
            }

            preparedStatement = Storage.getStorage().prepare("INSERT INTO vouchers_history (voucher_code, user_id, credits_redeemed, items_redeemed) VALUES (?, ?, ?, ?)", sqlConnection);
            preparedStatement.setString(1, voucherCode);
            preparedStatement.setInt(2, userId);

            if (voucher.getCredits() > 0) {
                preparedStatement.setInt(3, voucher.getCredits());
            } else {
                preparedStatement.setNull(3, Types.NULL);
            }

            if (itemsRedeemed.size() > 0) {
                // Clear all duplicated items
                Map<String, Integer> distinctItems = new HashMap<>();

                for (CatalogueItem item : itemsRedeemed) {
                    distinctItems.merge(item.getSaleCode(), 1, Integer::sum);
                }

                StringBuilder stringBuilder = new StringBuilder();

                for (Map.Entry<String, Integer> kvp : distinctItems.entrySet()) {
                    stringBuilder.append(kvp.getValue());
                    stringBuilder.append(",");
                    stringBuilder.append(kvp.getKey());
                    stringBuilder.append("|");
                }

                preparedStatement.setString(4, stringBuilder.substring(0, stringBuilder.length() - 1));
            } else {
                preparedStatement.setNull(4, Types.NULL);
            }

            try {
                preparedStatement.executeUpdate();
            } catch (SQLException e) {
                if (e.getErrorCode() != DUPLICATE_KEY) {
                    throw e;
                }

                sqlConnection.rollback(); // this user already redeemed it (parallel redeem from web and hotel)
                return false;
            }

            preparedStatement.close();

            if (voucher.getCredits() > 0) {
                preparedStatement = Storage.getStorage().prepare("UPDATE users SET credits = credits + ? WHERE id = ?", sqlConnection);
                preparedStatement.setInt(1, voucher.getCredits());
                preparedStatement.setInt(2, userId);
                preparedStatement.executeUpdate();
            }

            sqlConnection.commit();
            return true;
        } catch (Exception e) {
            try {
                if (sqlConnection != null) {
                    sqlConnection.rollback();
                }
            } catch (SQLException ignored) {
                // the connection is gone, nothing was committed
            }

            Storage.logError(e);
        } finally {
            try {
                if (sqlConnection != null) {
                    sqlConnection.setAutoCommit(true);
                }
            } catch (SQLException e) {
                Storage.logError(e);
            }

            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return false;
    }
}
