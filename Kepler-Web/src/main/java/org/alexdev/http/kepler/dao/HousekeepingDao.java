package org.alexdev.http.kepler.dao;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.game.ban.BanType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Queries of the housekeeping (staff) pages. Lists are returned as rows (column label -> value, dates as text), the
 * templates read them like objects ({{ row.username }}).
 */
public class HousekeepingDao {
    public static final int PAGE_SIZE = 25;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Counts for the dashboard.
     */
    public static Map<String, Object> getStats() {
        return rows("SELECT (SELECT COUNT(*) FROM users) AS users, " +
                "(SELECT COUNT(*) FROM items WHERE room_id > 0) AS roomItems, " +
                "(SELECT COUNT(*) FROM items WHERE room_id = 0) AS inventoryItems, " +
                "(SELECT COUNT(*) FROM groups_details) AS groups, " +
                "(SELECT COUNT(*) FROM items_pets) AS pets, " +
                "(SELECT COUNT(*) FROM items_photos) AS photos, " +
                "(SELECT COUNT(*) FROM users_bans WHERE banned_until > UNIX_TIMESTAMP()) AS bans").get(0);
    }

    /**
     * Newest (or last online) users, one page.
     *
     * @param sortBy "created_at" or "last_online" (the caller only passes these two)
     */
    public static List<Map<String, Object>> getPlayers(int page, boolean zeroCredits, String sortBy) {
        String order = sortBy.equals("last_online") ? "last_online" : "created_at";
        return rows("SELECT id, username, figure, motto, credits, rank, " +
                "IF(last_online > 0, FROM_UNIXTIME(last_online), NULL) AS lastOnline, created_at AS createdAt FROM users " +
                (zeroCredits ? "WHERE credits = 0 " : "") + "ORDER BY " + order + " DESC, id DESC LIMIT ? OFFSET ?", PAGE_SIZE + 1, page * PAGE_SIZE);
    }

    /**
     * Search users by name (contains), id or email (exact, case-insensitive).
     */
    public static List<Map<String, Object>> searchPlayers(String field, String query) {
        String select = "SELECT id, username, email, figure, motto, credits, rank, " +
                "IF(last_online > 0, FROM_UNIXTIME(last_online), NULL) AS lastOnline FROM users ";

        return switch (field) {
            case "id" -> rows(select + "WHERE id = ?", query);
            case "email" -> rows(select + "WHERE email = ? LIMIT 100", query);
            default -> rows(select + "WHERE username LIKE ? ESCAPE '!' ORDER BY username LIMIT 100",
                    "%" + query.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        };
    }

    /**
     * Add (or with a negative amount remove) credits; the balance never goes below 0.
     *
     * @return true, if the balance changed
     */
    public static boolean addCredits(int userId, int amount) {
        return update("UPDATE users SET credits = credits + ? WHERE id = ? AND credits + ? >= 0", amount, userId, amount) > 0;
    }

    public static String getEmail(int userId) {
        var rows = rows("SELECT email FROM users WHERE id = ?", userId);
        return rows.isEmpty() ? "" : (String) rows.get(0).get("email");
    }

    public static void setRank(int userId, int rank) {
        update("UPDATE users SET rank = ? WHERE id = ?", rank, userId);
    }

    /**
     * Active bans (users_bans.banned_until is a unix time), with the user name for user bans.
     */
    public static List<Map<String, Object>> getActiveBans(int page) {
        return rows("SELECT b.ban_type AS type, b.banned_value AS value, b.message, FROM_UNIXTIME(b.banned_until) AS bannedUntil, " +
                "u.username FROM users_bans b LEFT JOIN users u ON b.ban_type = 'USER_ID' AND u.id = b.banned_value " +
                "WHERE b.banned_until > UNIX_TIMESTAMP() ORDER BY b.banned_until DESC LIMIT ? OFFSET ?", PAGE_SIZE + 1, page * PAGE_SIZE);
    }

    /**
     * Ban a value. users_bans has one row per value (primary key banned_value), so an old (expired) ban is replaced.
     */
    public static void ban(BanType type, String value, long bannedUntil, String message) {
        update("INSERT INTO users_bans (ban_type, banned_value, banned_until, message) VALUES (?, ?, ?, ?) " +
                "ON DUPLICATE KEY UPDATE ban_type = VALUES(ban_type), banned_until = VALUES(banned_until), message = VALUES(message)",
                type.name(), value, bannedUntil, message);
    }

    /**
     * @return true, if a ban was removed
     */
    public static boolean unban(BanType type, String value) {
        return update("DELETE FROM users_bans WHERE ban_type = ? AND banned_value = ?", type.name(), value) > 0;
    }

    /**
     * Highest rank of the users whose latest logged IP (users_ip_logs, as PlayerDetails.isBanned checks it) is ip.
     *
     * @return the rank, 0 if nobody uses it
     */
    public static int highestRankOnLatestIp(String ip) {
        var result = rows("SELECT MAX(u.rank) AS maxRank FROM users u JOIN users_ip_logs l ON l.user_id = u.id " +
                "WHERE l.ip_address = ? AND l.created_at = (SELECT MAX(l2.created_at) FROM users_ip_logs l2 WHERE l2.user_id = u.id)", ip);
        return result.isEmpty() || result.get(0).get("maxRank") == null ? 0 : ((Number) result.get(0).get("maxRank")).intValue();
    }

    public static List<Map<String, Object>> getRoomAds() {
        return rows("SELECT a.id, a.room_id AS roomId, a.url, a.image, a.enabled, a.is_loading_ad AS loadingAd, r.name AS roomName " +
                "FROM rooms_ads a LEFT JOIN rooms r ON r.id = a.room_id ORDER BY a.id");
    }

    public static void createRoomAd(int roomId, String image, String url, boolean enabled) {
        update("INSERT INTO rooms_ads (room_id, image, url, enabled, is_loading_ad) VALUES (?, ?, ?, ?, 0)", roomId, image, url, enabled);
    }

    public static boolean saveRoomAd(int id, int roomId, String image, String url, boolean enabled) {
        return update("UPDATE rooms_ads SET room_id = ?, image = ?, url = ?, enabled = ? WHERE id = ?", roomId, image, url, enabled, id) > 0;
    }

    public static boolean deleteRoomAd(int id) {
        return update("DELETE FROM rooms_ads WHERE id = ?", id) > 0;
    }

    public static List<Map<String, Object>> getRoomBadges() {
        return rows("SELECT b.room_id AS roomId, b.badge, r.name AS roomName FROM rooms_entry_badges b " +
                "LEFT JOIN rooms r ON r.id = b.room_id ORDER BY b.room_id, b.badge");
    }

    public static void addRoomBadge(int roomId, String badge) {
        update("INSERT IGNORE INTO rooms_entry_badges (room_id, badge) VALUES (?, ?)", roomId, badge);
    }

    public static boolean deleteRoomBadge(int roomId, String badge) {
        return update("DELETE FROM rooms_entry_badges WHERE room_id = ? AND badge = ?", roomId, badge) > 0;
    }

    public static boolean roomExists(int roomId) {
        return !rows("SELECT 1 FROM rooms WHERE id = ?", roomId).isEmpty();
    }

    /**
     * Transactions of a user in the last month (users_transactions, newest first).
     */
    public static List<Map<String, Object>> getTransactions(int userId) {
        return rows("SELECT item_id AS itemId, catalogue_id AS catalogueId, amount, description, credit_cost AS credits, " +
                "created_at AS createdAt FROM users_transactions WHERE user_id = ? AND created_at > NOW() - INTERVAL 1 MONTH " +
                "ORDER BY created_at DESC LIMIT 500", userId);
    }

    /**
     * Transactions that contain an item id (item_id is a comma separated list).
     */
    public static List<Map<String, Object>> getTransactionsByItem(int itemId) {
        return rows("SELECT t.item_id AS itemId, t.catalogue_id AS catalogueId, t.amount, t.description, t.credit_cost AS credits, " +
                "t.created_at AS createdAt, u.username FROM users_transactions t LEFT JOIN users u ON u.id = t.user_id " +
                "WHERE FIND_IN_SET(?, t.item_id) ORDER BY t.created_at DESC LIMIT 500", String.valueOf(itemId));
    }

    /**
     * Log a housekeeping action into housekeeping_audit_log (also used by the in-game moderation tool).
     *
     * @param action "ban_user" or "housekeeping"
     */
    public static void log(String action, int userId, int targetId, String message, String extraNotes) {
        update("INSERT INTO housekeeping_audit_log (action, user_id, target_id, message, extra_notes) VALUES (?, ?, ?, ?, ?)",
                action, userId, targetId, cut(message), cut(extraNotes));
    }

    private static String cut(String s) {
        return s.length() > 255 ? s.substring(0, 255) : s;
    }

    /**
     * Run a SELECT; DATETIME values become "yyyy-MM-dd HH:mm:ss" text.
     */
    static List<Map<String, Object>> rows(String sql, Object... params) {
        List<Map<String, Object>> rows = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(sql, sqlConnection);
            bind(preparedStatement, params);
            resultSet = preparedStatement.executeQuery();
            ResultSetMetaData meta = resultSet.getMetaData();

            while (resultSet.next()) {
                Map<String, Object> row = new LinkedHashMap<>();

                for (int i = 1; i <= meta.getColumnCount(); i++) {
                    Object value = resultSet.getObject(i);

                    if (value instanceof Timestamp timestamp) {
                        value = timestamp.toLocalDateTime();
                    }

                    if (value instanceof LocalDateTime dateTime) {
                        value = DATE_FORMAT.format(dateTime);
                    }

                    row.put(meta.getColumnLabel(i), value);
                }

                rows.add(row);
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return rows;
    }

    /**
     * Run an INSERT/UPDATE/DELETE.
     *
     * @return the changed rows, -1 on error
     */
    static int update(String sql, Object... params) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(sql, sqlConnection);
            bind(preparedStatement, params);
            return preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
            return -1;
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    private static void bind(PreparedStatement preparedStatement, Object... params) throws Exception {
        for (int i = 0; i < params.length; i++) {
            preparedStatement.setObject(i + 1, params[i]);
        }
    }
}
