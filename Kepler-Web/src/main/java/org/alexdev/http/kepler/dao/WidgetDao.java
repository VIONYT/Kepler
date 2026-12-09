package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.homes.Widget;
import org.alexdev.kepler.dao.Storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Stickers, notes, backgrounds and widgets of users (cms_stickers, group_id = 0 for homes) and items of group pages
 * (group_id = group: group widgets with user_id 0, stickers/notes with the user_id of the admin who placed them).
 */
public class WidgetDao {
    /**
     * All items of a user (placed and inventory).
     */
    public static List<Widget> getWidgets(int userId) {
        List<Widget> widgets = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM cms_stickers WHERE user_id = ? AND group_id = 0", sqlConnection);
            preparedStatement.setInt(1, userId);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                widgets.add(fill(resultSet));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return widgets;
    }

    /**
     * One home item by id (any owner), or null.
     */
    public static Widget getWidget(int id) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM cms_stickers WHERE id = ? AND group_id = 0", sqlConnection);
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

    /**
     * One group page item by id, or null.
     */
    public static Widget getGroupWidget(int id) {
        List<Widget> widgets = list("SELECT * FROM cms_stickers WHERE id = ? AND group_id > 0", id);
        return widgets.isEmpty() ? null : widgets.get(0);
    }

    /**
     * All items of a group page (placed ones and the group widgets that are not placed).
     */
    public static List<Widget> getGroupWidgets(int groupId) {
        return list("SELECT * FROM cms_stickers WHERE group_id = ?", groupId);
    }

    /**
     * Put an item from the user's inventory on a group page.
     *
     * @return true, if it was still in the inventory
     */
    public static boolean moveToGroup(int id, int userId, int groupId, int x, int y, int z) {
        return GroupsDao.update("UPDATE cms_stickers SET group_id = ?, is_placed = 1, x = ?, y = ?, z = ? WHERE id = ? AND user_id = ? " +
                "AND user_id > 0 AND group_id = 0 AND is_placed = 0", groupId, x, y, z, id, userId) > 0;
    }

    /**
     * Save position, skin, placed flag and extra data of a group page item.
     */
    public static void saveGroupItem(Widget widget) {
        GroupsDao.update("UPDATE cms_stickers SET x = ?, y = ?, z = ?, skin_id = ?, is_placed = ?, extra_data = ? WHERE id = ? AND group_id = ?",
                widget.getX(), widget.getY(), widget.getZ(), widget.getSkinId(), widget.isPlaced() ? 1 : 0, widget.getExtraData(),
                widget.getId(), widget.getGroupId());
    }

    /**
     * A sticker placed by a user goes back to that user's inventory.
     */
    public static void returnFromGroup(int id, int groupId) {
        GroupsDao.update("UPDATE cms_stickers SET group_id = 0, is_placed = 0, x = 0, y = 0, z = 0 WHERE id = ? AND group_id = ? AND user_id > 0", id, groupId);
    }

    public static void deleteGroupItem(int id, int groupId) {
        GroupsDao.update("DELETE FROM cms_stickers WHERE id = ? AND group_id = ?", id, groupId);
    }

    public static void create(int userId, int x, int y, int z, int skinId, int stickerId, String text, boolean isPlaced) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("INSERT INTO cms_stickers (user_id, x, y, z, skin_id, sticker_id, text, is_placed) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", sqlConnection);
            preparedStatement.setInt(1, userId);
            preparedStatement.setInt(2, x);
            preparedStatement.setInt(3, y);
            preparedStatement.setInt(4, z);
            preparedStatement.setInt(5, skinId);
            preparedStatement.setInt(6, stickerId);
            preparedStatement.setString(7, text);
            preparedStatement.setInt(8, isPlaced ? 1 : 0);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    /**
     * Save position, skin, placed flag and extra data of an item (only the owner's row is changed).
     */
    public static void save(Widget widget) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("UPDATE cms_stickers SET x = ?, y = ?, z = ?, skin_id = ?, is_placed = ?, extra_data = ? WHERE id = ? AND user_id = ? AND group_id = 0", sqlConnection);
            preparedStatement.setInt(1, widget.getX());
            preparedStatement.setInt(2, widget.getY());
            preparedStatement.setInt(3, widget.getZ());
            preparedStatement.setInt(4, widget.getSkinId());
            preparedStatement.setInt(5, widget.isPlaced() ? 1 : 0);
            preparedStatement.setString(6, widget.getExtraData());
            preparedStatement.setInt(7, widget.getId());
            preparedStatement.setInt(8, widget.getUserId());
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    /**
     * Place a note from the inventory with its text (the text cannot be changed later) on the home or a group page.
     *
     * @return true, if the note was still in the user's inventory
     */
    public static boolean placeNote(int id, int userId, int groupId, String text, int skinId, int x, int y, int z) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("UPDATE cms_stickers SET text = ?, skin_id = ?, x = ?, y = ?, z = ?, is_placed = 1, group_id = ? WHERE id = ? AND user_id = ? AND group_id = 0 AND is_placed = 0", sqlConnection);
            preparedStatement.setString(1, text);
            preparedStatement.setInt(2, skinId);
            preparedStatement.setInt(3, x);
            preparedStatement.setInt(4, y);
            preparedStatement.setInt(5, z);
            preparedStatement.setInt(6, groupId);
            preparedStatement.setInt(7, id);
            preparedStatement.setInt(8, userId);
            return preparedStatement.executeUpdate() > 0;
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return false;
    }

    public static void delete(int id, int userId) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("DELETE FROM cms_stickers WHERE id = ? AND user_id = ? AND group_id = 0", sqlConnection);
            preparedStatement.setInt(1, id);
            preparedStatement.setInt(2, userId);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    private static List<Widget> list(String query, int id) {
        List<Widget> widgets = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(query, sqlConnection);
            preparedStatement.setInt(1, id);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                widgets.add(fill(resultSet));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return widgets;
    }

    private static Widget fill(ResultSet resultSet) throws SQLException {
        Widget widget = new Widget(resultSet.getInt("id"), resultSet.getInt("user_id"), resultSet.getInt("x"), resultSet.getInt("y"),
                resultSet.getInt("z"), resultSet.getInt("sticker_id"), resultSet.getInt("skin_id"), resultSet.getString("text"),
                resultSet.getBoolean("is_placed"), resultSet.getString("extra_data"));
        widget.setGroupId(resultSet.getInt("group_id"));
        return widget;
    }
}
