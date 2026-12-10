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
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;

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

    // Users with a visible home and no active ban (the join hits the ban's primary key; NOT EXISTS was materialized)
    private static final String HABBOS_SELECT = "SELECT u.id, u.username, u.figure, u.motto, u.created_at, u.is_online, u.online_status_visible ";
    private static final String HABBOS_FILTER = "LEFT JOIN users_bans b ON b.banned_value = CAST(u.id AS CHAR) AND b.ban_type = 'USER_ID' " +
            "AND b.banned_until > UNIX_TIMESTAMP() WHERE u.profile_visible = 1 AND b.banned_value IS NULL ";
    private static final String HABBOS = HABBOS_SELECT + "FROM users u " + HABBOS_FILTER;

    // A random seek takes the first user id in [r, r + window): users after a gap of deleted ids weigh at most this much
    private static final int RANDOM_SEEK_WINDOW = 100;

    // Below this id span ORDER BY RAND() reads at most a few thousand rows
    private static final int RANDOM_SHUFFLE_MAX_IDS = 2000;

    // Hot groups the tab shows (10 + 10 under "more")
    private static final int HOT_GROUPS_CACHED = 20;
    private static volatile List<Integer> hotGroupIds;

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
     * Groups with the most new members in the last 30 days, then the most members. The order comes from the cache
     * {@link #refreshHotGroups()} fills, the groups themselves are read fresh (renamed/deleted groups show at once).
     *
     * @param limit max. groups, offset + limit must not exceed {@link #HOT_GROUPS_CACHED}
     */
    public static List<CmsGroup> getHotGroups(int limit, int offset) {
        List<Integer> ids = hotGroupIds;

        if (ids == null) {
            refreshHotGroups();
            ids = hotGroupIds;
        }

        List<Integer> page = ids.subList(Math.min(offset, ids.size()), Math.min(offset + limit, ids.size()));

        if (page.isEmpty()) {
            return List.of();
        }

        List<CmsGroup> groups = GroupsDao.query("SELECT * FROM groups_details WHERE id IN (" +
                String.join(", ", Collections.nCopies(page.size(), "?")) + ")", page.toArray());
        groups.sort(Comparator.comparingInt(group -> page.indexOf(group.getId())));
        return groups;
    }

    /**
     * Order of the hot groups (Watchdog, every 30 seconds): counting all memberships is too slow for every click on
     * the tab of a big hotel, so new members move a group up at the next refresh.
     */
    public static void refreshHotGroups() {
        hotGroupIds = GroupsDao.query("SELECT g.* FROM groups_details g LEFT JOIN (SELECT group_id, COUNT(*) AS members, " +
                "SUM(created_at > NOW() - INTERVAL 30 DAY) AS recent FROM groups_memberships WHERE is_pending = 0 GROUP BY group_id) m " +
                "ON m.group_id = g.id ORDER BY COALESCE(m.recent, 0) DESC, COALESCE(m.members, 0) DESC, g.id DESC LIMIT ?", HOT_GROUPS_CACHED)
                .stream().map(CmsGroup::getId).toList();
    }

    /**
     * Random users whose home may be shown (profile_visible) and who are not banned. Small hotels shuffle all users;
     * bigger ones pick random ids on the bare primary key (one row per seek) and drop hidden/banned picks, so a block of
     * banned or hidden users neither slows the page down nor favours the user after it. Too few hits: shuffle all.
     */
    public static List<CommunityHabbo> getRandomHabbos(int limit) {
        int[] range = idRange();

        if (range[1] - range[0] < RANDOM_SHUFFLE_MAX_IDS) {
            return habbos(HABBOS + "ORDER BY RAND() LIMIT ?", limit);
        }

        // shortcut: a user right after deleted ids is picked up to RANDOM_SEEK_WINDOW times as often, fine unless
        // the hotel deletes many users in a row
        String seek = "(" + HABBOS_SELECT + "FROM (SELECT id FROM users WHERE id >= ? AND id < ? ORDER BY id LIMIT 1) p " +
                "JOIN users u ON u.id = p.id " + HABBOS_FILTER + ")";
        String query = String.join(" UNION ALL ", Collections.nCopies(limit * 2, seek));
        Map<Integer, CommunityHabbo> found = new LinkedHashMap<>();

        for (int round = 0; round < 3 && found.size() < limit; round++) {
            Object[] ids = ThreadLocalRandom.current().ints(limit * 2, range[0], range[1] + 1)
                    .boxed().flatMap(id -> Stream.of(id, id + RANDOM_SEEK_WINDOW)).toArray();

            for (var habbo : habbos(query, ids)) {
                if (found.size() < limit) {
                    found.putIfAbsent(habbo.getId(), habbo);
                }
            }
        }

        // mostly hidden/banned/deleted ids: the old full shuffle, unbiased
        return found.size() < limit ? habbos(HABBOS + "ORDER BY RAND() LIMIT ?", limit) : new ArrayList<>(found.values());
    }

    private static int[] idRange() {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT COALESCE(MIN(id), 0), COALESCE(MAX(id), 0) FROM users", sqlConnection);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                return new int[]{resultSet.getInt(1), resultSet.getInt(2)};
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return new int[]{0, 0};
    }

    private static List<CommunityHabbo> habbos(String query, Object... params) {
        List<CommunityHabbo> habbos = new ArrayList<>();
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(query, sqlConnection);

            for (int i = 0; i < params.length; i++) {
                preparedStatement.setObject(i + 1, params[i]);
            }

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
