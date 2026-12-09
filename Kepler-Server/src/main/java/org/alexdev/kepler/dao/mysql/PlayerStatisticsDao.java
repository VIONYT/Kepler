package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.game.player.statistics.PlayerStatistic;

import java.sql.Connection;
import java.sql.PreparedStatement;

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
}
