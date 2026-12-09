package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.homes.GuestbookEntry;
import org.alexdev.kepler.dao.Storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Guestbook entries of homes (cms_guestbook_entries, home_id = owner id, group_id = 0) and of group pages
 * (home_id = 0, group_id = group id).
 */
public class GuestbookDao {
    public static final int MAX_ENTRIES = 500;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm:ss a", Locale.ENGLISH);
    private static final String SELECT = "SELECT e.*, u.username, u.figure, u.is_online, u.online_status_visible FROM cms_guestbook_entries e " +
            "INNER JOIN users u ON u.id = e.user_id WHERE ";

    /**
     * Add an entry, unless the user posted to the same guestbook in the last 10 seconds or 20 times in the last day
     * (flood control, checked in the INSERT itself).
     *
     * @return the new entry id, or -1 if refused or on error
     */
    public static int create(int userId, int homeId, int groupId, String message) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("INSERT INTO cms_guestbook_entries (user_id, home_id, group_id, message) " +
                    "SELECT ?, ?, ?, ? FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM cms_guestbook_entries WHERE user_id = ? AND home_id = ? " +
                    "AND group_id = ? AND created_at > NOW() - INTERVAL 1 DAY HAVING COUNT(*) >= 20 OR MAX(created_at) > NOW() - INTERVAL 10 SECOND)", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setInt(2, homeId);
            preparedStatement.setInt(3, groupId);
            preparedStatement.setString(4, message);
            preparedStatement.setInt(5, userId);
            preparedStatement.setInt(6, homeId);
            preparedStatement.setInt(7, groupId);
            preparedStatement.executeUpdate();
            resultSet = preparedStatement.getGeneratedKeys();

            if (resultSet.next()) {
                return resultSet.getInt(1);
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return -1;
    }

    /**
     * Entries of a home, newest first (at most 500).
     */
    public static List<GuestbookEntry> getEntries(int homeId, int groupId) {
        List<GuestbookEntry> entries = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(SELECT + "e.home_id = ? AND e.group_id = ? ORDER BY e.id DESC LIMIT " + MAX_ENTRIES, sqlConnection);
            preparedStatement.setInt(1, homeId);
            preparedStatement.setInt(2, groupId);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                entries.add(fill(resultSet));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return entries;
    }

    /**
     * One entry, or null.
     */
    public static GuestbookEntry getEntry(int id) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(SELECT + "e.id = ?", sqlConnection);
            preparedStatement.setInt(1, id);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                return fill(resultSet);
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

    public static void delete(int id, int homeId, int groupId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("DELETE FROM cms_guestbook_entries WHERE id = ? AND home_id = ? AND group_id = ?", sqlConnection);
            preparedStatement.setInt(1, id);
            preparedStatement.setInt(2, homeId);
            preparedStatement.setInt(3, groupId);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    private static GuestbookEntry fill(ResultSet resultSet) throws SQLException {
        return new GuestbookEntry(resultSet.getInt("id"), resultSet.getInt("user_id"), resultSet.getInt("home_id"), resultSet.getInt("group_id"),
                resultSet.getString("message"), resultSet.getTimestamp("created_at").toLocalDateTime().format(DATE_FORMAT),
                resultSet.getString("username"), resultSet.getString("figure"),
                resultSet.getBoolean("is_online") && resultSet.getBoolean("online_status_visible"));
    }
}
