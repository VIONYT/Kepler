package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.groups.CmsGroup;
import org.alexdev.http.kepler.game.groups.GroupMemberEntry;
import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.game.groups.GroupMemberRank;
import org.alexdev.kepler.util.DateUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Groups as managed by the website: groups_details, groups_memberships, users.favourite_group, the group page items
 * (cms_stickers with group_id) and the group edit sessions. The game server only reads these tables and must be told
 * about changes with RCON (refreshgroupperms, refreshgroup, groupdeleted).
 */
public class GroupsDao {
    public static final int EDIT_SESSION_SECONDS = 30 * 60;

    public static CmsGroup get(int groupId) {
        List<CmsGroup> groups = query("SELECT * FROM groups_details WHERE id = ?", groupId);
        return groups.isEmpty() ? null : groups.get(0);
    }

    public static CmsGroup getByAlias(String alias) {
        List<CmsGroup> groups = query("SELECT * FROM groups_details WHERE alias = ?", alias);
        return groups.isEmpty() ? null : groups.get(0);
    }

    /**
     * Groups a user owns or is a (not pending) member of, by name.
     */
    public static List<CmsGroup> getJoinedGroups(int userId) {
        return query("SELECT * FROM groups_details WHERE owner_id = ? OR id IN (SELECT group_id FROM groups_memberships " +
                "WHERE user_id = ? AND is_pending = 0) ORDER BY name", userId, userId);
    }

    /**
     * Buy a group: take the credits (only if the user has enough) and create the group with its page widgets
     * ({sticker_id, x, y, z, is_placed}) in one transaction.
     *
     * @return the new group id, or 0 if the user has too few credits or on error
     */
    public static int purchase(int userId, int cost, String name, String description, List<int[]> widgets) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            sqlConnection.setAutoCommit(false);

            preparedStatement = Storage.getStorage().prepare("UPDATE users SET credits = credits - ? WHERE id = ? AND credits >= ? AND (? = 0 OR " +
                    AccountDao.NOT_IN_HOTEL + ")", sqlConnection);
            preparedStatement.setInt(1, cost);
            preparedStatement.setInt(2, userId);
            preparedStatement.setInt(3, cost);
            preparedStatement.setInt(4, cost);

            if (preparedStatement.executeUpdate() == 0) {
                sqlConnection.rollback();
                return 0;
            }

            preparedStatement.close();
            preparedStatement = Storage.getStorage().prepare("INSERT INTO groups_details (name, description, owner_id) VALUES (?, ?, ?)", sqlConnection);
            preparedStatement.setString(1, name);
            preparedStatement.setString(2, description);
            preparedStatement.setInt(3, userId);
            preparedStatement.executeUpdate();
            resultSet = preparedStatement.getGeneratedKeys();
            int groupId = resultSet.next() ? resultSet.getInt(1) : 0;

            if (groupId == 0) {
                sqlConnection.rollback();
                return 0;
            }

            preparedStatement.close();
            preparedStatement = Storage.getStorage().prepare("INSERT INTO cms_stickers (user_id, group_id, sticker_id, x, y, z, is_placed, skin_id, text) VALUES (0, ?, ?, ?, ?, ?, ?, 1, '')", sqlConnection);

            for (int[] widget : widgets) {
                preparedStatement.setInt(1, groupId);
                preparedStatement.setInt(2, widget[0]);
                preparedStatement.setInt(3, widget[1]);
                preparedStatement.setInt(4, widget[2]);
                preparedStatement.setInt(5, widget[3]);
                preparedStatement.setInt(6, widget[4]);
                preparedStatement.addBatch();
            }

            preparedStatement.executeBatch();
            sqlConnection.commit();
            return groupId;
        } catch (Exception e) {
            rollback(sqlConnection);
            Storage.logError(e);
        } finally {
            autoCommit(sqlConnection);
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return 0;
    }

    public static void saveSettings(CmsGroup group) {
        update("UPDATE groups_details SET name = ?, description = ?, group_type = ?, forum_type = ?, forum_premission = ?, " +
                        "alias = ?, room_id = ? WHERE id = ?", group.getName(), group.getDescription(), group.getGroupType(),
                group.getForumType(), group.getForumPermission(), group.getAlias().isEmpty() ? null : group.getAlias(),
                group.getRoomId(), group.getId());
    }

    /**
     * Link a room of the owner to the group (rooms.group_id is kept for the website, the server uses
     * groups_details.room_id). A room that belongs to another group is not taken and the old link is then kept;
     * room id 0 unlinks.
     *
     * @return true, if linked (or unlinked for room id 0)
     */
    public static boolean linkRoom(int groupId, int ownerId, int roomId) {
        if (roomId > 0 && update("UPDATE rooms SET group_id = ? WHERE id = ? AND owner_id = ? AND group_id IN (0, ?)",
                groupId, roomId, ownerId, groupId) == 0) {
            return false;
        }

        update("UPDATE rooms SET group_id = 0 WHERE group_id = ? AND id <> ?", groupId, roomId);
        return true;
    }

    /**
     * The ids of the owner's rooms that are free or already linked to this group.
     */
    public static Set<Integer> getLinkableRoomIds(int ownerId, int groupId) {
        Set<Integer> ids = new HashSet<>();
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT id FROM rooms WHERE owner_id = ? AND group_id IN (0, ?)", sqlConnection);
            preparedStatement.setInt(1, ownerId);
            preparedStatement.setInt(2, groupId);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                ids.add(resultSet.getInt("id"));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return ids;
    }

    public static boolean aliasExists(String alias) {
        return !query("SELECT * FROM groups_details WHERE alias = ?", alias).isEmpty();
    }

    public static void saveBadge(int groupId, String badge) {
        update("UPDATE groups_details SET badge = ? WHERE id = ?", badge, groupId);
    }

    public static void saveBackground(int groupId, String background) {
        update("UPDATE groups_details SET background = ? WHERE id = ?", background, groupId);
    }

    /**
     * Users that have this group as favourite group (they need an RCON refreshgroupperms after a change).
     */
    public static List<Integer> getFavouriteUsers(int groupId) {
        List<Integer> users = new ArrayList<>();
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT id FROM users WHERE favourite_group = ?", sqlConnection);
            preparedStatement.setInt(1, groupId);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                users.add(resultSet.getInt("id"));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return users;
    }

    /**
     * Delete a group with everything that belongs to it in one transaction. Stickers and notes that admins placed on
     * the page go back to their inventory, the group widgets are deleted.
     */
    public static void delete(int groupId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            sqlConnection.setAutoCommit(false);

            for (String query : List.of(
                    "DELETE FROM cms_stickers WHERE group_id = ? AND user_id = 0",
                    "UPDATE cms_stickers SET group_id = 0, is_placed = 0, x = 0, y = 0, z = 0 WHERE group_id = ?",
                    "DELETE FROM cms_guestbook_entries WHERE group_id = ?",
                    "DELETE FROM cms_forums_read_replies WHERE reply_id IN (SELECT r.id FROM cms_forum_replies r INNER JOIN cms_forum_threads t ON t.id = r.thread_id WHERE t.group_id = ?)",
                    "DELETE FROM cms_forum_replies WHERE thread_id IN (SELECT id FROM cms_forum_threads WHERE group_id = ?)",
                    "DELETE FROM cms_forum_threads WHERE group_id = ?",
                    "DELETE FROM groups_edit_sessions WHERE group_id = ?",
                    "DELETE FROM groups_memberships WHERE group_id = ?",
                    "UPDATE users SET favourite_group = 0 WHERE favourite_group = ?",
                    "UPDATE rooms SET group_id = 0 WHERE group_id = ?",
                    "DELETE FROM users_tags WHERE group_id = ?",
                    "DELETE FROM groups_details WHERE id = ?")) {
                preparedStatement = Storage.getStorage().prepare(query, sqlConnection);
                preparedStatement.setInt(1, groupId);
                preparedStatement.executeUpdate();
                preparedStatement.close();
            }

            sqlConnection.commit();
        } catch (Exception e) {
            rollback(sqlConnection);
            Storage.logError(e);
        } finally {
            autoCommit(sqlConnection);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    // Members

    /**
     * Add a membership (members of exclusive groups start pending). Nothing happens if a row exists.
     */
    public static boolean addMember(int userId, int groupId, boolean isPending) {
        return update("INSERT IGNORE INTO groups_memberships (user_id, group_id, member_rank, is_pending) VALUES (?, ?, '1', ?)",
                userId, groupId, isPending ? 1 : 0) > 0;
    }

    public static boolean removeMember(int userId, int groupId) {
        return update("DELETE FROM groups_memberships WHERE user_id = ? AND group_id = ?", userId, groupId) > 0;
    }

    /**
     * Change the rank of a (not pending) member to member or administrator.
     */
    public static boolean setRank(int userId, int groupId, GroupMemberRank rank) {
        return update("UPDATE groups_memberships SET member_rank = ? WHERE user_id = ? AND group_id = ? AND is_pending = 0",
                String.valueOf(rank.getRankId()), userId, groupId) > 0;
    }

    public static boolean acceptMember(int userId, int groupId) {
        return update("UPDATE groups_memberships SET is_pending = 0, member_rank = '1' WHERE user_id = ? AND group_id = ? AND is_pending = 1", userId, groupId) > 0;
    }

    public static void setFavourite(int userId, int groupId) {
        update("UPDATE users SET favourite_group = ? WHERE id = ?", groupId, userId);
    }

    /**
     * Clear the favourite group of a user if it is this group.
     *
     * @return true, if it was the favourite group
     */
    public static boolean resetFavourite(int userId, int groupId) {
        return update("UPDATE users SET favourite_group = 0 WHERE id = ? AND favourite_group = ?", userId, groupId) > 0;
    }

    private static final String MEMBERS = "SELECT * FROM (" +
            "SELECT u.id, u.username, u.figure, u.created_at, u.favourite_group, '3' AS member_rank FROM users u WHERE u.id = ? AND ? = 0 " +
            "UNION ALL SELECT u.id, u.username, u.figure, u.created_at, u.favourite_group, m.member_rank FROM groups_memberships m " +
            "INNER JOIN users u ON u.id = m.user_id WHERE m.group_id = ? AND m.is_pending = ? AND m.user_id <> ?" +
            ") members WHERE username LIKE ? ESCAPE '!'";

    /**
     * Members (with the owner) or pending members of a group, owner and admins first, then by name.
     */
    public static List<GroupMemberEntry> getMembers(CmsGroup group, boolean isPending, String search, int page, int perPage) {
        List<GroupMemberEntry> members = new ArrayList<>();
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(MEMBERS + " ORDER BY member_rank DESC, username LIMIT ? OFFSET ?", sqlConnection);
            setMemberParams(preparedStatement, group, isPending, search);
            preparedStatement.setInt(7, perPage);
            preparedStatement.setInt(8, (Math.max(1, page) - 1) * perPage);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                members.add(new GroupMemberEntry(resultSet.getInt("id"), resultSet.getString("username"), resultSet.getString("figure"),
                        resultSet.getTimestamp("created_at").toLocalDateTime().format(HomesDao.DATE_FORMAT),
                        GroupMemberRank.getByRankId(Integer.parseInt(resultSet.getString("member_rank"))),
                        resultSet.getInt("favourite_group") == group.getId()));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return members;
    }

    public static int countMembers(CmsGroup group, boolean isPending, String search) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(MEMBERS.replace("SELECT * FROM (", "SELECT COUNT(*) FROM ("), sqlConnection);
            setMemberParams(preparedStatement, group, isPending, search);
            resultSet = preparedStatement.executeQuery();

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

        return 0;
    }

    private static void setMemberParams(PreparedStatement preparedStatement, CmsGroup group, boolean isPending, String search) throws SQLException {
        String like = search == null ? "" : search.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        preparedStatement.setInt(1, group.getOwnerId());
        preparedStatement.setInt(2, isPending ? 1 : 0);
        preparedStatement.setInt(3, group.getId());
        preparedStatement.setInt(4, isPending ? 1 : 0);
        preparedStatement.setInt(5, group.getOwnerId());
        preparedStatement.setString(6, "%" + like + "%");
    }

    // Edit sessions (one per user)

    public static void startEditSession(int userId, int groupId) {
        update("INSERT INTO groups_edit_sessions (user_id, group_id, expire) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE " +
                "group_id = VALUES(group_id), expire = VALUES(expire)", userId, groupId, DateUtil.getCurrentTimeSeconds() + EDIT_SESSION_SECONDS);
    }

    /**
     * The group a user is editing, or 0. The user must still be an admin of the group.
     */
    public static int getEditGroup(int userId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT s.group_id FROM groups_edit_sessions s INNER JOIN groups_details g ON g.id = s.group_id " +
                    "WHERE s.user_id = ? AND s.expire > ? AND (g.owner_id = s.user_id OR EXISTS (SELECT 1 FROM groups_memberships m " +
                    "WHERE m.group_id = s.group_id AND m.user_id = s.user_id AND m.is_pending = 0 AND m.member_rank IN ('2', '3')))", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setLong(2, DateUtil.getCurrentTimeSeconds());
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                return resultSet.getInt("group_id");
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return 0;
    }

    public static long getEditExpire(int userId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT expire FROM groups_edit_sessions WHERE user_id = ?", sqlConnection);
            preparedStatement.setInt(1, userId);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                return resultSet.getLong("expire");
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return 0;
    }

    public static void endEditSession(int userId) {
        update("DELETE FROM groups_edit_sessions WHERE user_id = ?", userId);
    }

    /**
     * Tags of a group (users_tags rows with this group_id, managed by the database/CMS).
     */
    public static List<String> getTags(int groupId) {
        List<String> tags = new ArrayList<>();
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT DISTINCT tag FROM users_tags WHERE group_id = ? ORDER BY tag", sqlConnection);
            preparedStatement.setInt(1, groupId);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                tags.add(resultSet.getString("tag"));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return tags;
    }

    static List<CmsGroup> query(String query, Object... params) {
        List<CmsGroup> groups = new ArrayList<>();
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
                groups.add(new CmsGroup(resultSet.getInt("id"), resultSet.getString("name"), resultSet.getString("description"),
                        resultSet.getInt("owner_id"), resultSet.getInt("room_id"), resultSet.getString("badge"),
                        resultSet.getString("background"), resultSet.getInt("group_type"), resultSet.getInt("forum_type"),
                        resultSet.getInt("forum_premission"), resultSet.getString("alias"),
                        resultSet.getTimestamp("created_at").toLocalDateTime()));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return groups;
    }

    static int update(String query, Object... params) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(query, sqlConnection);

            for (int i = 0; i < params.length; i++) {
                preparedStatement.setObject(i + 1, params[i]);
            }

            return preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return 0;
    }

    static void rollback(Connection sqlConnection) {
        try {
            if (sqlConnection != null) {
                sqlConnection.rollback();
            }
        } catch (SQLException e) {
            Storage.logError(e);
        }
    }

    static void autoCommit(Connection sqlConnection) {
        try {
            if (sqlConnection != null) {
                sqlConnection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            Storage.logError(e);
        }
    }
}
