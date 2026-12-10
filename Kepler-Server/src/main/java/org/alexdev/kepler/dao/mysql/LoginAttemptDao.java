package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.util.DateUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.concurrent.TimeUnit;

/**
 * Failed-login throttle in the table users_login_attempts, shared by the website (login, housekeeping login,
 * password checks) and the game server's password login (TRY_LOGIN): at most 5 attempts per account and IP and 50
 * per account (all IPs, against distributed guessing) in a fixed window of 15 minutes. Only attempts within the per-IP
 * limit count for the account (at most 5 per IP), so the per-account limit lets someone with 10 or more IPs lock an
 * account for 15 minutes; the per-IP limit alone would let them guess without end.
 */
public class LoginAttemptDao {
    public static final int MAX_PER_IP = 5;
    public static final int MAX_PER_ACCOUNT = 50;
    public static final long WINDOW = TimeUnit.MINUTES.toSeconds(15);

    private static final String ACCOUNT = ""; // ip_address of the per-account row

    /**
     * Count one attempt for the account from this IP before the password check, so parallel requests cannot all
     * pass. Only for existing accounts (unknown names must not create rows).
     *
     * @return true if the attempt may go ahead, false if a limit is reached (or the database failed)
     */
    public static boolean reserveAttempt(int userId, String ip) {
        long now = DateUtil.getCurrentTimeSeconds();
        // && : attempts refused by the per-IP limit must not count for the account, else one IP could lock it
        return countAttempt(userId, ip, now) <= MAX_PER_IP && countAttempt(userId, ACCOUNT, now) <= MAX_PER_ACCOUNT;
    }

    /**
     * Correct password: reset the counter of this account and IP (the per-account one keeps counting).
     */
    public static void clearAttempts(int userId, String ip) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("DELETE FROM users_login_attempts WHERE user_id = ? AND ip_address = ?", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setString(2, ip);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    /**
     * Delete rows whose window has passed (they would be reset on the next attempt anyway).
     */
    public static void deleteExpired() {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("DELETE FROM users_login_attempts WHERE window_start <= ?", sqlConnection);
            preparedStatement.setLong(1, DateUtil.getCurrentTimeSeconds() - WINDOW);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    /**
     * Atomically add one attempt (a new window starts once the old one has passed).
     *
     * @return the attempts in the current window including this one, Integer.MAX_VALUE on database errors
     */
    private static int countAttempt(int userId, String ip, long now) {
        int attempts = Integer.MAX_VALUE;

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            // LAST_INSERT_ID(x) hands the new count back to this connection; attempts = 1 only right after a reset
            preparedStatement = Storage.getStorage().prepare("INSERT INTO users_login_attempts (user_id, ip_address, attempts, window_start) VALUES (?, ?, LAST_INSERT_ID(1), ?) " +
                    "ON DUPLICATE KEY UPDATE attempts = LAST_INSERT_ID(IF(window_start <= ?, 1, attempts + 1)), window_start = IF(attempts = 1, VALUES(window_start), window_start)", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setString(2, ip);
            preparedStatement.setLong(3, now);
            preparedStatement.setLong(4, now - WINDOW);
            preparedStatement.executeUpdate();
            Storage.closeSilently(preparedStatement);

            preparedStatement = Storage.getStorage().prepare("SELECT LAST_INSERT_ID()", sqlConnection);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                attempts = resultSet.getInt(1);
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return attempts;
    }
}
