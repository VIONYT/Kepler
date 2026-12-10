package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.game.groups.Group;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class GroupDao {
    /**
     * Get the groups a user owns or is a (non-pending) member of, groups are managed by the website.
     *
     * @param userId the user id
     * @return the list of groups
     */
    public static List<Group> getJoinedGroups(int userId) {
        List<Group> groupList = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM groups_details WHERE owner_id = ? OR id IN " +
                    "(SELECT group_id FROM groups_memberships WHERE user_id = ? AND is_pending = 0)", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setInt(2, userId);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                groupList.add(fill(resultSet));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            if (resultSet != null) Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return groupList;
    }

    private static Group fill(ResultSet resultSet) throws SQLException {
        return new Group(resultSet.getInt("id"), resultSet.getString("name"), resultSet.getString("description"),
                resultSet.getInt("owner_id"), resultSet.getInt("room_id"), resultSet.getString("badge"));
    }
}
