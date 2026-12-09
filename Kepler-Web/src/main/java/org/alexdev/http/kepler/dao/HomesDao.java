package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.homes.HomeProfile;
import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.util.DateUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Homes: background (homes_details), edit sessions (homes_edit_sessions), ratings (homes_ratings) and the owner's
 * account values the home shows.
 */
public class HomesDao {
    public static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);
    public static final int EDIT_SESSION_SECONDS = 30 * 60;

    /**
     * The background of a home, or null if the user never edited the home (then the default home is shown).
     */
    public static String getBackground(int userId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT background FROM homes_details WHERE user_id = ?", sqlConnection);
            preparedStatement.setInt(1, userId);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                return resultSet.getString("background");
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return null;
    }

    /**
     * Create the home row.
     *
     * @return true, if it was created now (false if it existed already)
     */
    public static boolean create(int userId) {
        return update("INSERT IGNORE INTO homes_details (user_id) VALUES (?)", userId) > 0;
    }

    public static void saveBackground(int userId, String background) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("UPDATE homes_details SET background = ? WHERE user_id = ?", sqlConnection);
            preparedStatement.setString(1, background);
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
     * Start (or restart) the edit session of a user, it expires after 30 minutes.
     */
    public static void startEditSession(int userId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("INSERT INTO homes_edit_sessions (user_id, expire) VALUES (?, ?) ON DUPLICATE KEY UPDATE expire = VALUES(expire)", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setLong(2, DateUtil.getCurrentTimeSeconds() + EDIT_SESSION_SECONDS);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    public static boolean hasEditSession(int userId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT 1 FROM homes_edit_sessions WHERE user_id = ? AND expire > ?", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setLong(2, DateUtil.getCurrentTimeSeconds());
            resultSet = preparedStatement.executeQuery();
            return resultSet.next();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return false;
    }

    public static void endEditSession(int userId) {
        update("DELETE FROM homes_edit_sessions WHERE user_id = ?", userId);
    }

    /**
     * Ratings of a home: voter id -> rating (1-5).
     */
    public static Map<Integer, Integer> getRatings(int homeId) {
        Map<Integer, Integer> ratings = new HashMap<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT user_id, rating FROM homes_ratings WHERE home_id = ?", sqlConnection);
            preparedStatement.setInt(1, homeId);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                ratings.put(resultSet.getInt("user_id"), resultSet.getInt("rating"));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return ratings;
    }

    /**
     * Rate a home, once per user (primary key user_id + home_id).
     *
     * @return true, if the vote was stored
     */
    public static boolean rate(int userId, int homeId, int rating) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("INSERT IGNORE INTO homes_ratings (user_id, home_id, rating) VALUES (?, ?, ?)", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setInt(2, homeId);
            preparedStatement.setInt(3, rating);
            return preparedStatement.executeUpdate() > 0;
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return false;
    }

    public static void resetRatings(int homeId) {
        update("DELETE FROM homes_ratings WHERE home_id = ?", homeId);
    }

    /**
     * Account values of a home owner that PlayerDetails does not have, or null if the user does not exist.
     */
    public static HomeProfile getProfile(int userId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT created_at, is_online, online_status_visible, profile_visible FROM users WHERE id = ?", sqlConnection);
            preparedStatement.setInt(1, userId);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                return new HomeProfile(resultSet.getTimestamp("created_at").toLocalDateTime().format(DATE_FORMAT),
                        resultSet.getBoolean("is_online") && resultSet.getBoolean("online_status_visible"),
                        resultSet.getBoolean("profile_visible"));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return null;
    }

    private static int update(String query, int userId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(query, sqlConnection);
            preparedStatement.setInt(1, userId);
            return preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return 0;
    }
}
