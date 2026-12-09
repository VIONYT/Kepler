package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.groups.DiscussionReply;
import org.alexdev.http.kepler.game.groups.DiscussionTopic;
import org.alexdev.kepler.dao.Storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Group discussion forums: threads (cms_forum_threads), their posts (cms_forum_replies, the first one opens the
 * thread) and which posts a user has read (cms_forums_read_replies). Posts older than 7 days count as read.
 */
public class ForumDao {
    private static final String READ = "(r.created_at < NOW() - INTERVAL 7 DAY OR EXISTS (SELECT 1 FROM cms_forums_read_replies rr " +
            "WHERE rr.reply_id = r.id AND rr.user_id = ?)) AS has_read";

    private static final String TOPICS_SELECT = "SELECT t.*, c.username AS creator_name, u.username AS last_reply_name, r.created_at AS last_message_at, " +
            "(SELECT COUNT(*) FROM cms_forum_replies x WHERE x.thread_id = t.id) AS reply_count, " + READ + " " +
            "FROM cms_forum_threads t " +
            "INNER JOIN cms_forum_replies r ON r.id = (SELECT MAX(x.id) FROM cms_forum_replies x WHERE x.thread_id = t.id) " +
            "LEFT JOIN users c ON c.id = t.poster_id LEFT JOIN users u ON u.id = r.poster_id ";

    private static final String TOPICS = TOPICS_SELECT + "WHERE t.group_id = ? ";

    private static final String REPLIES = "SELECT r.*, u.username, u.figure, u.is_online, u.online_status_visible, u.badge, u.badge_active, " +
            "u.favourite_group, g.badge AS group_badge, (SELECT COUNT(*) FROM cms_forum_replies x WHERE x.poster_id = r.poster_id) AS forum_messages, " +
            READ + " FROM cms_forum_replies r LEFT JOIN users u ON u.id = r.poster_id LEFT JOIN groups_details g ON g.id = u.favourite_group " +
            "WHERE r.thread_id = ? ";

    public static int countTopics(int groupId) {
        return count("SELECT COUNT(*) FROM cms_forum_threads WHERE group_id = ?", groupId);
    }

    /**
     * Threads of a group: sticky ones first, then by the newest post.
     */
    public static List<DiscussionTopic> getTopics(int groupId, int page, int perPage, int userId) {
        return topics(TOPICS + "ORDER BY t.is_stickied DESC, r.id DESC LIMIT ? OFFSET ?", userId, groupId, perPage, (page - 1) * perPage);
    }

    /**
     * Threads with the newest posts of all public forums (community page). Private forums are left out, their titles
     * are for members only.
     */
    public static List<DiscussionTopic> getRecentTopics(int limit, int offset, int userId) {
        return topics(TOPICS_SELECT + "INNER JOIN groups_details g ON g.id = t.group_id WHERE g.forum_type = 0 " +
                "ORDER BY r.id DESC LIMIT ? OFFSET ?", userId, limit, offset);
    }

    public static DiscussionTopic getTopic(int groupId, int topicId, int userId) {
        List<DiscussionTopic> topics = topics(TOPICS + "AND t.id = ?", userId, groupId, topicId);
        return topics.isEmpty() ? null : topics.get(0);
    }

    /**
     * Create a thread with its first post in one transaction.
     *
     * @return the thread id, or 0 on error
     */
    public static int createTopic(int groupId, int userId, String title, String message) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            sqlConnection.setAutoCommit(false);

            preparedStatement = Storage.getStorage().prepare("INSERT INTO cms_forum_threads (topic_title, poster_id, group_id) VALUES (?, ?, ?)", sqlConnection);
            preparedStatement.setString(1, title);
            preparedStatement.setInt(2, userId);
            preparedStatement.setInt(3, groupId);
            preparedStatement.executeUpdate();
            resultSet = preparedStatement.getGeneratedKeys();
            int topicId = resultSet.next() ? resultSet.getInt(1) : 0;
            preparedStatement.close();

            preparedStatement = Storage.getStorage().prepare("INSERT INTO cms_forum_replies (thread_id, message, poster_id) VALUES (?, ?, ?)", sqlConnection);
            preparedStatement.setInt(1, topicId);
            preparedStatement.setString(2, message);
            preparedStatement.setInt(3, userId);
            preparedStatement.executeUpdate();

            sqlConnection.commit();
            return topicId;
        } catch (Exception e) {
            GroupsDao.rollback(sqlConnection);
            Storage.logError(e);
        } finally {
            GroupsDao.autoCommit(sqlConnection);
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return 0;
    }

    public static void saveTopic(DiscussionTopic topic) {
        GroupsDao.update("UPDATE cms_forum_threads SET topic_title = ?, is_open = ?, is_stickied = ? WHERE id = ?",
                topic.getTopicTitle(), topic.isOpen() ? 1 : 0, topic.isStickied() ? 1 : 0, topic.getId());
    }

    public static void deleteTopic(int topicId) {
        GroupsDao.update("DELETE FROM cms_forums_read_replies WHERE reply_id IN (SELECT id FROM cms_forum_replies WHERE thread_id = ?)", topicId);
        GroupsDao.update("DELETE FROM cms_forum_replies WHERE thread_id = ?", topicId);
        GroupsDao.update("DELETE FROM cms_forum_threads WHERE id = ?", topicId);
    }

    public static void incrementViews(int topicId) {
        GroupsDao.update("UPDATE cms_forum_threads SET views = views + 1 WHERE id = ?", topicId);
    }

    public static int countReplies(int topicId) {
        return count("SELECT COUNT(*) FROM cms_forum_replies WHERE thread_id = ?", topicId);
    }

    public static List<DiscussionReply> getReplies(int topicId, int page, int perPage, int userId) {
        return replies(REPLIES + "ORDER BY r.id LIMIT ? OFFSET ?", userId, topicId, perPage, (page - 1) * perPage);
    }

    public static DiscussionReply getReply(int topicId, int replyId) {
        List<DiscussionReply> replies = replies(REPLIES + "AND r.id = ?", 0, topicId, replyId);
        return replies.isEmpty() ? null : replies.get(0);
    }

    /**
     * The id of the post that opened the thread.
     */
    public static int getFirstReplyId(int topicId) {
        return count("SELECT MIN(id) FROM cms_forum_replies WHERE thread_id = ?", topicId);
    }

    public static void createReply(int topicId, int userId, String message) {
        GroupsDao.update("INSERT INTO cms_forum_replies (thread_id, message, poster_id) VALUES (?, ?, ?)", topicId, message, userId);
    }

    public static void editReply(int replyId, String message, boolean markEdited) {
        GroupsDao.update("UPDATE cms_forum_replies SET message = ?, is_edited = IF(?, 1, is_edited), modified_at = NOW() WHERE id = ?",
                message, markEdited ? 1 : 0, replyId);
    }

    public static void markDeleted(int replyId) {
        GroupsDao.update("UPDATE cms_forum_replies SET is_deleted = 1, modified_at = NOW() WHERE id = ?", replyId);
    }

    public static void deleteReply(int replyId) {
        GroupsDao.update("DELETE FROM cms_forums_read_replies WHERE reply_id = ?", replyId);
        GroupsDao.update("DELETE FROM cms_forum_replies WHERE id = ?", replyId);
    }

    /**
     * The text of the user's newest post (flood check), or null.
     */
    public static String getLastMessage(int userId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT message FROM cms_forum_replies WHERE poster_id = ? ORDER BY id DESC LIMIT 1", sqlConnection);
            preparedStatement.setInt(1, userId);
            resultSet = preparedStatement.executeQuery();
            return resultSet.next() ? resultSet.getString("message") : null;
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return null;
    }

    public static int countUserReplies(int userId) {
        return count("SELECT COUNT(*) FROM cms_forum_replies WHERE poster_id = ?", userId);
    }

    public static void markRead(int userId, List<DiscussionReply> replies) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("INSERT IGNORE INTO cms_forums_read_replies (user_id, reply_id) VALUES (?, ?)", sqlConnection);

            for (DiscussionReply reply : replies) {
                preparedStatement.setInt(1, userId);
                preparedStatement.setInt(2, reply.getId());
                preparedStatement.addBatch();
            }

            preparedStatement.executeBatch();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    private static List<DiscussionTopic> topics(String query, Object... params) {
        List<DiscussionTopic> topics = new ArrayList<>();
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = prepare(sqlConnection, query, params);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                topics.add(new DiscussionTopic(resultSet.getInt("id"), resultSet.getInt("group_id"), resultSet.getString("topic_title"),
                        resultSet.getInt("poster_id"), name(resultSet.getString("creator_name")), name(resultSet.getString("last_reply_name")),
                        resultSet.getInt("reply_count"), resultSet.getBoolean("is_open"), resultSet.getBoolean("is_stickied"),
                        resultSet.getInt("views"), resultSet.getTimestamp("created_at").toLocalDateTime(),
                        resultSet.getTimestamp("last_message_at").toLocalDateTime(), !resultSet.getBoolean("has_read")));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return topics;
    }

    private static List<DiscussionReply> replies(String query, Object... params) {
        List<DiscussionReply> replies = new ArrayList<>();
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = prepare(sqlConnection, query, params);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                replies.add(new DiscussionReply(resultSet.getInt("id"), resultSet.getInt("poster_id"),
                        resultSet.getBoolean("is_deleted") ? "" : resultSet.getString("message"),
                        name(resultSet.getString("username")), resultSet.getString("figure"),
                        resultSet.getBoolean("is_online") && resultSet.getBoolean("online_status_visible"),
                        resultSet.getBoolean("badge_active") ? resultSet.getString("badge") : null,
                        resultSet.getInt("favourite_group"), resultSet.getString("group_badge"), resultSet.getInt("forum_messages"),
                        resultSet.getBoolean("is_edited"), resultSet.getBoolean("is_deleted"),
                        resultSet.getTimestamp("created_at").toLocalDateTime(), resultSet.getTimestamp("modified_at").toLocalDateTime(),
                        !resultSet.getBoolean("has_read")));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return replies;
    }

    private static int count(String query, int id) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = prepare(sqlConnection, query, id);
            resultSet = preparedStatement.executeQuery();
            return resultSet.next() ? resultSet.getInt(1) : 0;
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return 0;
    }

    private static PreparedStatement prepare(Connection sqlConnection, String query, Object... params) throws SQLException {
        PreparedStatement preparedStatement = Storage.getStorage().prepare(query, sqlConnection);

        for (int i = 0; i < params.length; i++) {
            preparedStatement.setObject(i + 1, params[i]);
        }

        return preparedStatement;
    }

    private static String name(String username) {
        return username == null ? "" : username;
    }
}
