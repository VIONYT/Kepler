package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.game.groups.GroupMember;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

public class GroupMemberDao {
    /**
     * Get the membership of a user in a group.
     *
     * @param groupId the group id
     * @param userId the user id
     * @return the member, or null if there's no membership row
     */
    public static GroupMember getMember(int groupId, int userId) {
        GroupMember member = null;

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM groups_memberships WHERE group_id = ? AND user_id = ? LIMIT 1", sqlConnection);
            preparedStatement.setInt(1, groupId);
            preparedStatement.setInt(2, userId);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                member = new GroupMember(resultSet.getInt("user_id"), resultSet.getInt("group_id"),
                        resultSet.getBoolean("is_pending"), Integer.parseInt(resultSet.getString("member_rank")));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            if (resultSet != null) Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return member;
    }
}
