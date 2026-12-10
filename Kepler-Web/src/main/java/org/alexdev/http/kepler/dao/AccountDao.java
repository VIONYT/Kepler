package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.groups.CmsGroup;

import java.util.List;
import java.util.Map;

/**
 * Queries of the account pages (settings, friends, Habbo Club, credits history, games, collectables, tags). Lists are
 * rows like in {@link HousekeepingDao} (column label -> value, DATETIME as text).
 */
public class AccountDao {
    private static final String NOT_BANNED = "NOT EXISTS (SELECT 1 FROM users_bans b WHERE b.ban_type = 'USER_ID' " +
            "AND b.banned_value = CAST(u.id AS CHAR) AND b.banned_until > UNIX_TIMESTAMP())";

    /**
     * Account values that PlayerDetails does not load.
     */
    public static Map<String, Object> getSettings(int userId) {
        var rows = HousekeepingDao.rows("SELECT email, profile_visible, trade_enabled, trade_ban_expiration FROM users WHERE id = ?", userId);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }

    public static void savePreferences(int userId, String motto, boolean profileVisible, boolean onlineStatusVisible,
                                       boolean wordFilterEnabled, boolean allowFriendRequests, boolean allowStalking) {
        HousekeepingDao.update("UPDATE users SET motto = ?, profile_visible = ?, online_status_visible = ?, wordfilter_enabled = ?, " +
                "allow_friend_requests = ?, allow_stalking = ? WHERE id = ?", motto, profileVisible, onlineStatusVisible,
                wordFilterEnabled, allowFriendRequests, allowStalking, userId);
    }

    public static void saveMotto(int userId, String motto) {
        HousekeepingDao.update("UPDATE users SET motto = ? WHERE id = ?", motto, userId);
    }

    public static void saveTradeEnabled(int userId, boolean enabled) {
        HousekeepingDao.update("UPDATE users SET trade_enabled = ? WHERE id = ?", enabled, userId);
    }

    /**
     * The stored password hash of a user (users.password), or null if the account is gone.
     */
    public static String getPasswordHash(int userId) {
        var rows = HousekeepingDao.rows("SELECT password FROM users WHERE id = ?", userId);
        return rows.isEmpty() ? null : (String) rows.get(0).get("password");
    }

    /**
     * SQL condition on users: the web may only take credits while the user is not in the hotel. The game server shows
     * its cached balance and club and learns about web changes only later (async RCON refresh_credits/refresh_club).
     * Not needed against double spending: the game server takes credits and club days relative to the database too
     * (CurrencyDao.decreaseCredits, PlayerDao.buyClub), it keeps the hotel's view consistent.
     */
    public static final String NOT_IN_HOTEL = "is_online = 0";

    /**
     * Whether the user is logged in to the hotel (users.is_online).
     */
    public static boolean isInHotel(int userId) {
        return !HousekeepingDao.rows("SELECT 1 FROM users WHERE id = ? AND is_online = 1", userId).isEmpty();
    }

    /**
     * Buy Habbo Club days: credits are taken only if the user still has enough and is not in the hotel (one statement,
     * no negative balance, see {@link #NOT_IN_HOTEL}).
     * The expiry is extended like the game server's ClubSubscription.subscribeClub; club_subscribed (first
     * subscription) stays 0 for new members, so the game server offers the club_sofa gift at the next login.
     *
     * @return true, if bought
     */
    public static boolean buyClub(int userId, int credits, long seconds) {
        return HousekeepingDao.update("UPDATE users SET credits = credits - ?, club_expiration = " +
                "IF(club_expiration > UNIX_TIMESTAMP(), club_expiration, UNIX_TIMESTAMP() + 1) + ? WHERE id = ? AND credits >= ? AND " + NOT_IN_HOTEL,
                credits, seconds, userId, credits) == 1;
    }

    /**
     * Visible transactions of a user in one month, newest first.
     */
    public static List<Map<String, Object>> getTransactions(int userId, int year, int month) {
        return HousekeepingDao.rows("SELECT description, credit_cost AS credits, amount, created_at AS createdAt FROM users_transactions " +
                "WHERE user_id = ? AND is_visible = 1 AND YEAR(created_at) = ? AND MONTH(created_at) = ? ORDER BY created_at DESC LIMIT 500",
                userId, year, month);
    }

    /**
     * All-time game points (users.battleball_points / snowstorm_points) of users that are not banned.
     *
     * @param column battleball_points or snowstorm_points (never user input)
     */
    public static List<Map<String, Object>> getHighscores(String column, int limit, int offset) {
        return HousekeepingDao.rows("SELECT u.username AS name, u." + column + " AS score FROM users u WHERE u." + column + " > 0 AND " +
                NOT_BANNED + " ORDER BY u." + column + " DESC, u.id LIMIT ? OFFSET ?", limit, offset);
    }

    /**
     * The collectables rotations (catalogue_collectables) with the name/price of the active item: the visible item on
     * the admin page whose sprite is the active class name (like the game server's CollectableData).
     */
    public static List<Map<String, Object>> getCollectables() {
        return HousekeepingDao.rows("SELECT c.store_page AS storePage, c.admin_page AS adminPage, c.expiry, c.current_position AS position, " +
                "c.class_names AS classNames FROM catalogue_collectables c ORDER BY c.store_page");
    }

    public static Map<String, Object> getCatalogueItem(int pageId, String sprite) {
        var rows = HousekeepingDao.rows("SELECT ci.name, ci.description, ci.price FROM catalogue_items ci " +
                "INNER JOIN items_definitions d ON d.id = ci.definition_id WHERE FIND_IN_SET(?, ci.page_id) AND ci.is_hidden = 0 " +
                "AND d.sprite = ? ORDER BY ci.order_id LIMIT 1", String.valueOf(pageId), sprite);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public static Map<String, Object> getDefinition(String sprite) {
        var rows = HousekeepingDao.rows("SELECT name, description FROM items_definitions WHERE sprite = ? LIMIT 1", sprite);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * Friends of a user (either messenger_friends row direction), optionally filtered by name, ordered by last login.
     */
    public static List<Map<String, Object>> getFriends(int userId, String search, int limit, int offset) {
        return HousekeepingDao.rows("SELECT u.id, u.username, u.last_online AS lastOnline, (u.is_online = 1 AND u.online_status_visible = 1) AS online FROM users u WHERE u.id IN (" + FRIEND_IDS + ") " +
                "AND u.username LIKE ? ESCAPE '!' ORDER BY u.last_online DESC, u.id LIMIT ? OFFSET ?",
                userId, userId, likePattern(search), limit, offset);
    }

    public static int countFriends(int userId, String search) {
        var rows = HousekeepingDao.rows("SELECT COUNT(*) AS c FROM users u WHERE u.id IN (" + FRIEND_IDS + ") AND u.username LIKE ? ESCAPE '!'",
                userId, userId, likePattern(search));
        return rows.isEmpty() ? 0 : ((Number) rows.get(0).get("c")).intValue();
    }

    private static final String FRIEND_IDS = "SELECT to_id FROM messenger_friends WHERE from_id = ? UNION SELECT from_id FROM messenger_friends WHERE to_id = ?";

    /**
     * Remove a friendship in both row directions.
     *
     * @return true, if they were friends
     */
    public static boolean removeFriend(int userId, int friendId) {
        return HousekeepingDao.update("DELETE FROM messenger_friends WHERE (from_id = ? AND to_id = ?) OR (from_id = ? AND to_id = ?)",
                userId, friendId, friendId, userId) > 0;
    }

    /**
     * Users (profile visible, not banned) and groups that have this tag (users_tags), at most 100 each.
     */
    public static List<Map<String, Object>> searchUserTags(String tag) {
        return HousekeepingDao.rows("SELECT u.id, u.username AS name, u.motto, u.figure FROM users u WHERE u.profile_visible = 1 AND " + NOT_BANNED +
                " AND u.id IN (SELECT user_id FROM users_tags WHERE tag = ? AND room_id = 0 AND group_id = 0) ORDER BY u.username LIMIT 100", tag);
    }

    public static List<CmsGroup> searchGroupTags(String tag) {
        return GroupsDao.query("SELECT g.* FROM groups_details g WHERE g.id IN (SELECT group_id FROM users_tags WHERE tag = ? AND group_id > 0) " +
                "ORDER BY g.name LIMIT 100", tag);
    }

    /**
     * Users whose name starts with the text (for the friend search habblet), not the searching user.
     */
    public static List<Map<String, Object>> searchUsers(String prefix, int userId, int limit, int offset) {
        return HousekeepingDao.rows("SELECT u.id, u.username AS name, u.motto, u.figure FROM users u WHERE u.username LIKE ? ESCAPE '!' AND u.id <> ? " +
                "ORDER BY u.username LIMIT ? OFFSET ?", likePrefix(prefix), userId, limit, offset);
    }

    /**
     * Rooms owned by the user (quickmenu), by name.
     */
    public static List<Map<String, Object>> getOwnRooms(int userId) {
        return HousekeepingDao.rows("SELECT id, name FROM rooms WHERE owner_id = ? ORDER BY name LIMIT 100", userId);
    }

    /**
     * Number of users_tags rows with this user tag (tag fight).
     */
    public static int countTag(String tag) {
        var rows = HousekeepingDao.rows("SELECT COUNT(*) AS c FROM users_tags WHERE tag = ? AND room_id = 0 AND group_id = 0", tag);
        return rows.isEmpty() ? 0 : ((Number) rows.get(0).get("c")).intValue();
    }

    private static String likePattern(String text) {
        return "%" + escapeLike(text) + "%";
    }

    private static String likePrefix(String text) {
        return escapeLike(text) + "%";
    }

    private static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
