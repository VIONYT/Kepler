package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.stickers.StickerCategory;
import org.alexdev.http.kepler.game.stickers.StickerProduct;
import org.alexdev.http.kepler.game.stickers.StickerType;
import org.alexdev.kepler.dao.Storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Web store catalogue (cms_stickers_catalogue, cms_stickers_categories) and purchases.
 */
public class StoreDao {
    public static List<StickerCategory> getCategories() {
        List<StickerCategory> categories = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM cms_stickers_categories", sqlConnection);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                categories.add(new StickerCategory(resultSet.getInt("id"), resultSet.getString("name"), resultSet.getInt("min_rank"),
                        resultSet.getInt("category_type")));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return categories;
    }

    /**
     * Whether the user has the product (placed or in the inventory).
     */
    public static boolean owns(int userId, int productId) {
        return !HousekeepingDao.rows("SELECT 1 FROM cms_stickers WHERE user_id = ? AND sticker_id = ? LIMIT 1", userId, productId).isEmpty();
    }

    public static List<StickerProduct> getCatalogue() {
        List<StickerProduct> products = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM cms_stickers_catalogue ORDER BY id", sqlConnection);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                products.add(new StickerProduct(resultSet.getInt("id"), resultSet.getString("name"), resultSet.getString("description"),
                        resultSet.getInt("min_rank"), resultSet.getString("data"), resultSet.getInt("price"), resultSet.getInt("amount"),
                        resultSet.getInt("category_id"), StickerType.getByType(resultSet.getInt("type"))));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return products;
    }

    /**
     * Buy a product: take the credits and add product.amount items to the inventory in one transaction. The credits
     * are only taken if the user has enough (no negative balance, parallel purchases cannot spend them twice) and is
     * not in the hotel (the game server checks its cached balance, see {@link AccountDao#NOT_IN_HOTEL}). Free products
     * can be bought once (no unbounded cms_stickers/users_transactions growth).
     *
     * @return true, if bought
     */
    public static boolean purchase(int userId, StickerProduct product) {
        Connection sqlConnection = null;
        PreparedStatement updateCredits = null;
        PreparedStatement insertItems = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            sqlConnection.setAutoCommit(false);

            // the users row lock also serializes the free-product ownership check
            updateCredits = Storage.getStorage().prepare("UPDATE users SET credits = credits - ? WHERE id = ? AND credits >= ? AND IF(? > 0, " +
                    AccountDao.NOT_IN_HOTEL + ", NOT EXISTS (SELECT 1 FROM cms_stickers s WHERE s.user_id = users.id AND s.sticker_id = ?))", sqlConnection);
            updateCredits.setInt(1, product.getPrice());
            updateCredits.setInt(2, userId);
            updateCredits.setInt(3, product.getPrice());
            updateCredits.setInt(4, product.getPrice());
            updateCredits.setInt(5, product.getId());

            if (updateCredits.executeUpdate() == 0) {
                sqlConnection.rollback();
                return false;
            }

            insertItems = Storage.getStorage().prepare("INSERT INTO cms_stickers (user_id, sticker_id, text) VALUES (?, ?, '')", sqlConnection);

            for (int i = 0; i < product.getAmount(); i++) {
                insertItems.setInt(1, userId);
                insertItems.setInt(2, product.getId());
                insertItems.addBatch();
            }

            insertItems.executeBatch();
            sqlConnection.commit();
            return true;
        } catch (Exception e) {
            rollback(sqlConnection);
            Storage.logError(e);
        } finally {
            try {
                if (sqlConnection != null) {
                    sqlConnection.setAutoCommit(true);
                }
            } catch (SQLException e) {
                Storage.logError(e);
            }

            Storage.closeSilently(insertItems);
            Storage.closeSilently(updateCredits);
            Storage.closeSilently(sqlConnection);
        }

        return false;
    }

    private static void rollback(Connection sqlConnection) {
        try {
            if (sqlConnection != null) {
                sqlConnection.rollback();
            }
        } catch (SQLException e) {
            Storage.logError(e);
        }
    }
}
