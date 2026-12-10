package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;

import java.sql.Connection;
import java.sql.PreparedStatement;

public class TransactionDao {
    /**
     * Log a transaction into users_transactions (read by the website). Never throws, so a failed log
     * can not interrupt a purchase.
     *
     * @param userId the user id
     * @param itemId the item ids, comma separated
     * @param catalogueId the catalogue item id
     * @param amount the amount
     * @param description the description
     * @param creditCost the credits spent or received
     * @param pixelCost the pixels spent (always 0 on v14)
     * @param visible whether the user may see it in their transaction log
     */
    public static void createTransaction(int userId, String itemId, String catalogueId, int amount, String description, int creditCost, int pixelCost, boolean visible) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("INSERT INTO users_transactions (user_id, item_id, catalogue_id, amount, description, credit_cost, pixel_cost, is_visible) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setString(2, itemId);
            preparedStatement.setString(3, catalogueId);
            preparedStatement.setInt(4, amount);
            preparedStatement.setString(5, description);
            preparedStatement.setInt(6, creditCost);
            preparedStatement.setInt(7, pixelCost);
            preparedStatement.setInt(8, visible ? 1 : 0);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }
}
