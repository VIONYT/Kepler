package org.alexdev.http.kepler.dao;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.util.DateUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.concurrent.TimeUnit;

public class SiteDao {
    /**
     * Count users that were online in the last 30 days (users.last_online is a unix timestamp).
     *
     * @return the amount of users
     */
    public static int getLastVisits() {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        int count = 0;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT COUNT(*) FROM users WHERE last_online > ?", sqlConnection);
            preparedStatement.setLong(1, DateUtil.getCurrentTimeSeconds() - TimeUnit.DAYS.toSeconds(30));
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                count = resultSet.getInt(1);
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return count;
    }

    /**
     * Give the user a new single-use SSO ticket, the game server logs in with users.sso_ticket.
     *
     * @param userId the user id
     * @param ticket the ticket
     */
    public static void setSsoTicket(int userId, String ticket) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("UPDATE users SET sso_ticket = ? WHERE id = ?", sqlConnection);
            preparedStatement.setString(1, ticket);
            preparedStatement.setInt(2, userId);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    /**
     * Whether an account already uses this email address (case-insensitive).
     *
     * @param email the email address
     * @return true, if taken (also on a database error, so nothing gets registered then)
     */
    public static boolean emailExists(String email) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT id FROM users WHERE LOWER(email) = ? LIMIT 1", sqlConnection);
            preparedStatement.setString(1, email.toLowerCase());
            resultSet = preparedStatement.executeQuery();
            return resultSet.next();
        } catch (Exception e) {
            Storage.logError(e);
            return true;
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }
}
