package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.minimail.MinimailMessage;
import org.alexdev.kepler.dao.Storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * Table cms_minimail. Every query is limited to the copies the user owns (target_id), so nobody can read or change
 * another user's messages.
 */
public class MinimailDao {
    private static final String SELECT = "SELECT m.*, s.username AS sender_name, s.figure AS sender_figure, " +
            "t.username AS to_name FROM cms_minimail m LEFT JOIN users s ON s.id = m.sender_id " +
            "LEFT JOIN users t ON t.id = m.to_id ";

    /**
     * WHERE clause of a folder. Parameters: user id, then the conversation id twice for "conversation".
     */
    private static String folder(String label, boolean unreadOnly) {
        String where = "WHERE m.target_id = ? AND m.is_deleted = 0 AND ";

        return where + switch (label) {
            case "sent" -> "m.sender_id = m.target_id AND m.is_trash = 0";
            case "trash" -> "m.is_trash = 1";
            case "conversation" -> "(m.conversation_id = ? OR m.id = ?)";
            default -> "m.to_id = m.target_id AND m.is_trash = 0" + (unreadOnly ? " AND m.is_read = 0" : "");
        };
    }

    private static void setFolderParams(PreparedStatement preparedStatement, String label, int userId, int conversationId) throws SQLException {
        preparedStatement.setInt(1, userId);

        if (label.equals("conversation")) {
            preparedStatement.setInt(2, conversationId);
            preparedStatement.setInt(3, conversationId);
        }
    }

    /**
     * Messages of a folder, newest first.
     *
     * @param userId the owner
     * @param label inbox, sent, trash or conversation
     * @param conversationId the conversation (label conversation only)
     * @param unreadOnly only unread (inbox only)
     * @param offset first row
     * @param limit max. rows
     * @return the messages
     */
    public static List<MinimailMessage> getMessages(int userId, String label, int conversationId, boolean unreadOnly, int offset, int limit) {
        List<MinimailMessage> messages = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(SELECT + folder(label, unreadOnly) +
                    " ORDER BY m.date_sent DESC, m.id DESC LIMIT ? OFFSET ?", sqlConnection);
            setFolderParams(preparedStatement, label, userId, conversationId);

            int index = label.equals("conversation") ? 4 : 2;
            preparedStatement.setInt(index, limit);
            preparedStatement.setInt(index + 1, offset);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                messages.add(fill(resultSet));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return messages;
    }

    /**
     * Number of messages in a folder.
     */
    public static int count(int userId, String label, int conversationId, boolean unreadOnly) {
        int count = 0;

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT COUNT(*) FROM cms_minimail m " + folder(label, unreadOnly), sqlConnection);
            setFolderParams(preparedStatement, label, userId, conversationId);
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
     * A message copy of the user (not deleted).
     *
     * @param messageId the message id
     * @param userId the owner (target_id)
     * @return the message, or null if it is not the user's
     */
    public static MinimailMessage getMessage(int messageId, int userId) {
        MinimailMessage message = null;

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(SELECT + "WHERE m.id = ? AND m.target_id = ? AND m.is_deleted = 0", sqlConnection);
            preparedStatement.setInt(1, messageId);
            preparedStatement.setInt(2, userId);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                message = fill(resultSet);
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return message;
    }

    /**
     * Send a message: one copy for the sender ("Sent") and one for the recipient (inbox), in one transaction.
     *
     * @return true, if stored
     */
    public static boolean send(int senderId, int toId, String subject, String message, int conversationId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            sqlConnection.setAutoCommit(false);
            preparedStatement = Storage.getStorage().prepare("INSERT INTO cms_minimail (target_id, sender_id, to_id, subject, message, conversation_id) " +
                    "VALUES (?, ?, ?, ?, ?, ?), (?, ?, ?, ?, ?, ?)", sqlConnection);

            for (int owner : new int[] { senderId, toId }) {
                int offset = owner == senderId ? 0 : 6;
                preparedStatement.setInt(offset + 1, owner);
                preparedStatement.setInt(offset + 2, senderId);
                preparedStatement.setInt(offset + 3, toId);
                preparedStatement.setString(offset + 4, subject);
                preparedStatement.setString(offset + 5, message);
                preparedStatement.setInt(offset + 6, conversationId);
            }

            preparedStatement.executeUpdate();
            sqlConnection.commit();
            return true;
        } catch (Exception e) {
            try {
                if (sqlConnection != null) {
                    sqlConnection.rollback();
                }
            } catch (SQLException ignored) { }

            Storage.logError(e);
            return false;
        } finally {
            try {
                if (sqlConnection != null) {
                    sqlConnection.setAutoCommit(true);
                }
            } catch (SQLException ignored) { }

            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    /**
     * Mark the user's copy as read.
     */
    public static void setRead(int messageId, int userId) {
        update("UPDATE cms_minimail SET is_read = 1 WHERE id = ? AND target_id = ?", messageId, userId);
    }

    /**
     * Start a conversation (when a message gets its first reply): the replier's copy and the other party's twin copy.
     * The twin comes from the same INSERT in {@link #send}, so it has the same sender, recipient, text and date.
     * Only conversation_id of this pair's rows changes, nothing is read back.
     *
     * @param original the replier's copy
     * @param userId the replier (owner of original)
     * @param conversationId the conversation
     */
    public static void setConversation(MinimailMessage original, int userId, int conversationId) {
        int otherId = original.getSenderId() == userId ? original.getToId() : original.getSenderId();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("UPDATE cms_minimail SET conversation_id = ? " +
                    "WHERE sender_id = ? AND to_id = ? AND subject = ? AND message = ? AND date_sent = ? " +
                    "AND (conversation_id = 0 OR id = ?) AND ((id = ? AND target_id = ?) OR target_id = ?)", sqlConnection);
            preparedStatement.setInt(1, conversationId);
            preparedStatement.setInt(2, original.getSenderId());
            preparedStatement.setInt(3, original.getToId());
            preparedStatement.setString(4, original.getSubject());
            preparedStatement.setString(5, original.getMessage());
            preparedStatement.setTimestamp(6, Timestamp.valueOf(original.getDateSent()));
            preparedStatement.setInt(7, original.getId());
            preparedStatement.setInt(8, original.getId());
            preparedStatement.setInt(9, userId);
            preparedStatement.setInt(10, otherId);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    /**
     * Number of message copies the user sent (own "Sent" copies, also trashed/deleted ones) in the last hour.
     */
    public static int countSentLastHour(int userId) {
        int count = 0;

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT COUNT(*) FROM cms_minimail " +
                    "WHERE target_id = ? AND sender_id = ? AND date_sent > NOW() - INTERVAL 1 HOUR", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setInt(2, userId);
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
     * Move the user's copy to or out of the trash.
     */
    public static void setTrash(int messageId, int userId, boolean trash) {
        update("UPDATE cms_minimail SET is_trash = ? WHERE id = ? AND target_id = ? AND is_deleted = 0", trash ? 1 : 0, messageId, userId);
    }

    /**
     * Delete the user's copy for good (hidden, kept for staff).
     */
    public static void delete(int messageId, int userId) {
        update("UPDATE cms_minimail SET is_deleted = 1 WHERE id = ? AND target_id = ?", messageId, userId);
    }

    /**
     * Delete everything in the user's trash.
     */
    public static void emptyTrash(int userId) {
        update("UPDATE cms_minimail SET is_deleted = 1 WHERE target_id = ? AND is_trash = 1", userId);
    }

    private static void update(String query, int... params) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(query, sqlConnection);

            for (int i = 0; i < params.length; i++) {
                preparedStatement.setInt(i + 1, params[i]);
            }

            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    private static MinimailMessage fill(ResultSet resultSet) throws SQLException {
        return new MinimailMessage(resultSet.getInt("id"), resultSet.getInt("target_id"), resultSet.getInt("sender_id"),
                resultSet.getInt("to_id"), resultSet.getBoolean("is_read"), resultSet.getString("subject"), resultSet.getString("message"),
                resultSet.getTimestamp("date_sent").toLocalDateTime(), resultSet.getInt("conversation_id"), resultSet.getBoolean("is_trash"),
                resultSet.getString("sender_name"), resultSet.getString("sender_figure"), resultSet.getString("to_name"));
    }
}
