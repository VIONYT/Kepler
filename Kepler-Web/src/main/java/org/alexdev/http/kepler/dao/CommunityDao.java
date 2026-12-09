package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.community.CommunityHabbo;
import org.alexdev.http.kepler.game.community.CommunityRoom;
import org.alexdev.http.kepler.game.groups.CmsGroup;
import org.alexdev.kepler.dao.Storage;
import org.apache.commons.lang3.tuple.Pair;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Community page and recommendations: staff choices from cms_recommended, busiest/top rated rooms, hot groups,
 * random users and the user tag cloud.
 */
public class CommunityDao {
    // Rooms every user may see and enter without asking: open (accesstype 0), not hidden by staff, in a category
    // for normal users (rooms_categories.minrole_access).
    private static final String ROOMS = "SELECT r.id, r.name, r.description, r.owner_id, r.showname, r.visitors_now, r.visitors_max, " +
            "u.username FROM rooms r LEFT JOIN users u ON u.id = r.owner_id LEFT JOIN rooms_categories rc ON rc.id = r.category " +
            "LEFT JOIN cms_recommended c ON c.type = 'ROOM' AND c.recommended_id = r.id " +
            "WHERE r.accesstype = 0 AND r.is_hidden = 0 AND COALESCE(rc.minrole_access, 1) <= 1 ";

    /**
     * Recommended rooms (cms_recommended, staff picks first), padded with the busiest open user rooms.
     */
    public static List<CommunityRoom> getRecommendedRooms(int limit) {
        return rooms(ROOMS + "AND (c.recommended_id IS NOT NULL OR r.owner_id > 0) " +
                "ORDER BY c.recommended_id IS NULL, c.is_staff_pick DESC, r.visitors_now DESC, r.rating DESC, r.id LIMIT ?", limit);
    }

    /**
     * Rooms marked as staff pick in cms_recommended (no padding).
     */
    public static List<CommunityRoom> getStaffPickRooms(int limit) {
        return rooms(ROOMS + "AND c.is_staff_pick = 1 ORDER BY r.visitors_now DESC, r.id LIMIT ?", limit);
    }

    /**
     * Open user rooms with the best rating (rooms without votes are left out).
     */
    public static List<CommunityRoom> getTopRatedRooms(int limit) {
        return rooms(ROOMS + "AND r.owner_id > 0 AND r.rating > 0 ORDER BY r.rating DESC, r.visitors_now DESC, r.id LIMIT ?", limit);
    }

    /**
     * Groups in cms_recommended, by name.
     *
     * @param staffPick true for the staff picks, false for the recommended groups
     */
    public static List<CmsGroup> getRecommendedGroups(boolean staffPick) {
        return GroupsDao.query("SELECT g.* FROM cms_recommended c INNER JOIN groups_details g ON g.id = c.recommended_id " +
                "WHERE c.type = 'GROUP' AND c.is_staff_pick = ? ORDER BY g.name", staffPick ? 1 : 0);
    }

    /**
     * Groups with the most new members in the last 30 days, then the most members.
     */
    public static List<CmsGroup> getHotGroups(int limit, int offset) {
        // shortcut: two counting subqueries per group, fine for a few thousand groups; cache in the Watchdog if it gets slow
        return GroupsDao.query("SELECT g.* FROM groups_details g ORDER BY " +
                "(SELECT COUNT(*) FROM groups_memberships m WHERE m.group_id = g.id AND m.is_pending = 0 AND m.created_at > NOW() - INTERVAL 30 DAY) DESC, " +
                "(SELECT COUNT(*) FROM groups_memberships m WHERE m.group_id = g.id AND m.is_pending = 0) DESC, g.id DESC LIMIT ? OFFSET ?", limit, offset);
    }

    /**
     * Random users whose home may be shown (profile_visible) and who are not banned.
     */
    public static List<CommunityHabbo> getRandomHabbos(int limit) {
        List<CommunityHabbo> habbos = new ArrayList<>();
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            // shortcut: ORDER BY RAND() reads the whole users table, fine for some ten thousand users
            preparedStatement = Storage.getStorage().prepare("SELECT u.id, u.username, u.figure, u.motto, u.created_at, u.is_online, " +
                    "u.online_status_visible FROM users u WHERE u.profile_visible = 1 AND NOT EXISTS (SELECT 1 FROM users_bans b " +
                    "WHERE b.ban_type = 'USER_ID' AND b.banned_value = CAST(u.id AS CHAR) AND b.banned_until > UNIX_TIMESTAMP()) " +
                    "ORDER BY RAND() LIMIT ?", sqlConnection);
            preparedStatement.setInt(1, limit);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                habbos.add(new CommunityHabbo(resultSet.getInt("id"), resultSet.getString("username"), resultSet.getString("figure"),
                        resultSet.getString("motto"), resultSet.getTimestamp("created_at").toLocalDateTime().format(HomesDao.DATE_FORMAT),
                        resultSet.getBoolean("is_online") && resultSet.getBoolean("online_status_visible")));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return habbos;
    }

    /**
     * The most used user tags (users_tags rows without room/group) with a font size from 10 to 20 px, by name.
     */
    public static List<Pair<String, Integer>> getTagCloud(int limit) {
        List<Pair<String, Integer>> counts = new ArrayList<>();
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT tag, COUNT(*) AS amount FROM users_tags WHERE room_id = 0 AND group_id = 0 " +
                    "GROUP BY tag ORDER BY amount DESC, tag LIMIT ?", sqlConnection);
            preparedStatement.setInt(1, limit);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                counts.add(Pair.of(resultSet.getString("tag"), resultSet.getInt("amount")));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        int max = counts.stream().mapToInt(Pair::getValue).max().orElse(1);
        int min = counts.stream().mapToInt(Pair::getValue).min().orElse(1);

        return counts.stream()
                .map(tag -> Pair.of(tag.getKey(), max == min ? 15 : 10 + 10 * (tag.getValue() - min) / (max - min)))
                .sorted(Comparator.comparing(Pair::getKey))
                .toList();
    }

    private static List<CommunityRoom> rooms(String query, int limit) {
        List<CommunityRoom> rooms = new ArrayList<>();
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(query, sqlConnection);
            preparedStatement.setInt(1, limit);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                String ownerName = resultSet.getString("username");
                boolean showOwner = ownerName != null && resultSet.getInt("owner_id") > 0 && resultSet.getBoolean("showname");

                rooms.add(new CommunityRoom(resultSet.getInt("id"), resultSet.getString("name"), resultSet.getString("description"),
                        showOwner ? resultSet.getInt("owner_id") : 0, showOwner ? ownerName : "",
                        CommunityRoom.occupancyLevel(resultSet.getInt("visitors_now"), resultSet.getInt("visitors_max"))));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return rooms;
    }
}
