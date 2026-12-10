package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.game.player.statistics.PlayerStatistic;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

public class PlayerStatisticsDao {
    /**
     * Add to a statistic, the users_statistics row is created if it doesn't exist yet.
     *
     * @param userId the user id
     * @param statistic the statistic
     * @param value the amount to add
     */
    public static void incrementStatistic(int userId, PlayerStatistic statistic, long value) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("INSERT INTO users_statistics (user_id, " + statistic.getColumn() + ") VALUES (?, ?) " +
                    "ON DUPLICATE KEY UPDATE " + statistic.getColumn() + " = " + statistic.getColumn() + " + VALUES(" + statistic.getColumn() + ")", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setLong(2, value);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    /**
     * Get a statistic, 0 if the users_statistics row doesn't exist yet.
     *
     * @param userId the user id
     * @param statistic the statistic
     * @return the value
     */
    public static long getStatistic(int userId, PlayerStatistic statistic) {
        long value = 0;

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT " + statistic.getColumn() + " FROM users_statistics WHERE user_id = ?", sqlConnection);
            preparedStatement.setInt(1, userId);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                value = resultSet.getLong(1);
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            if (resultSet != null) {
                Storage.closeSilently(resultSet);
            }

            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return value;
    }

    /**
     * Set a statistic, the users_statistics row is created if it doesn't exist yet.
     *
     * @param userId the user id
     * @param statistic the statistic
     * @param value the new value
     */
    public static void setStatistic(int userId, PlayerStatistic statistic, long value) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("INSERT INTO users_statistics (user_id, " + statistic.getColumn() + ") VALUES (?, ?) " +
                    "ON DUPLICATE KEY UPDATE " + statistic.getColumn() + " = VALUES(" + statistic.getColumn() + ")", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setLong(2, value);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }
}
