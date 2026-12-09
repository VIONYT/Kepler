package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.game.catalogue.collectables.CollectableData;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

public class CollectablesDao {
    public static List<CollectableData> getCollectablesData() {
        List<CollectableData> collectableData = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM catalogue_collectables", sqlConnection);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                collectableData.add(new CollectableData(resultSet.getInt("store_page"), resultSet.getInt("admin_page"), resultSet.getLong("expiry"),
                        resultSet.getLong("lifetime"), resultSet.getInt("current_position"), resultSet.getString("class_names").split(",", -1)));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            if (resultSet != null) Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return collectableData;
    }

    public static void saveData(int storePage, int currentPosition, long expiry) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("UPDATE catalogue_collectables SET expiry = ?, current_position = ? WHERE store_page = ?", sqlConnection);
            preparedStatement.setLong(1, expiry);
            preparedStatement.setInt(2, currentPosition);
            preparedStatement.setInt(3, storePage);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }
}
