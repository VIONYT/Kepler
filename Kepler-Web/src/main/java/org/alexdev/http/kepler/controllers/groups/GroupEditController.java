package org.alexdev.http.kepler.controllers.groups;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.controllers.homes.HomesController;
import org.alexdev.http.kepler.controllers.homes.WidgetController;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.dao.WidgetDao;
import org.alexdev.http.kepler.game.groups.CmsGroup;
import org.alexdev.http.kepler.game.homes.Widget;
import org.alexdev.http.kepler.game.stickers.StickerType;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.util.List;

/**
 * Edit mode of a group front page. The habbo home scripts call the same /myhabbo/... endpoints as on a home; while
 * the user has a group edit session (groups_edit_sessions, owner or admin only) those endpoints come here. Stickers,
 * notes and backgrounds come from the user's own inventory, the group widgets belong to the group.
 */
public class GroupEditController {
    private record Editor(PlayerDetails user, CmsGroup group) { }

    /**
     * Whether the logged in user is editing a group page (then the /myhabbo/ edit endpoints act on that group).
     */
    public static boolean isEditing(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getViewer(webConnection);
        return user != null && GroupsDao.getEditGroup(user.getId()) > 0;
    }

    /**
     * The POSTing user and the group they are editing, or null (an empty response was sent).
     */
    private static Editor getEditor(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return null;
        }

        CmsGroup group = GroupsDao.get(GroupsDao.getEditGroup(user.getId()));

        if (group == null) {
            webConnection.send("");
            return null;
        }

        return new Editor(user, group);
    }

    /**
     * POST background, stickers, widgets, stickienotes ("id:x,y,z/..."): save the layout of the page and end the edit
     * session. The background must be one the user owns.
     */
    public static void save(WebConnection webConnection) {
        Editor editor = getEditor(webConnection);

        if (editor == null) {
            return;
        }

        int groupId = editor.group().getId();
        List<Widget> items = WidgetDao.getGroupWidgets(groupId);
        int backgroundId = parseInt(HomeUtil.param(webConnection, "background").split(":")[0]);

        WidgetDao.getWidgets(editor.user().getId()).stream().filter(w -> w.getId() == backgroundId && w.isType(StickerType.BACKGROUND))
                .findFirst().ifPresent(w -> GroupsDao.saveBackground(groupId, w.getProduct().getData()));

        for (String key : List.of("stickers", "widgets", "stickienotes")) {
            for (String item : HomeUtil.param(webConnection, key).split("/")) {
                String[] data = item.split("[:,]");

                if (data.length != 4) {
                    continue;
                }

                int id = parseInt(data[0]);

                items.stream().filter(w -> w.getId() == id && w.isPlaced()).findFirst().ifPresent(w -> {
                    w.setPosition(clamp(parseInt(data[1]), HomesController.MAX_X), clamp(parseInt(data[2]), HomesController.MAX_Y),
                            clamp(parseInt(data[3]), HomesController.MAX_Z));
                    WidgetDao.saveGroupItem(w);
                });
            }
        }

        GroupsDao.endEditSession(editor.user().getId());
        webConnection.send("<script language=\"JavaScript\" type=\"text/javascript\">\nwaitAndGo(" +
                HtmlUtil.jsonString(GameConfiguration.getInstance().getString("site.path") + editor.group().getPath()) + ");\n</script>\n");
    }

    /**
     * POST selectedStickerId, zindex: put a sticker from the user's inventory on the page.
     */
    public static void placeSticker(WebConnection webConnection) {
        Editor editor = getEditor(webConnection);

        if (editor == null) {
            return;
        }

        int id = HomeUtil.intParam(webConnection, "selectedStickerId");
        Widget sticker = WidgetDao.getWidget(id);

        if (sticker == null || sticker.getUserId() != editor.user().getId() || sticker.isPlaced() || !sticker.isType(StickerType.STICKER)
                || isLimitReached(editor) || !WidgetDao.moveToGroup(id, editor.user().getId(), editor.group().getId(), 20, 30, zIndex(webConnection))) {
            webConnection.send("");
            return;
        }

        webConnection.headers().put("X-JSON", "[\"" + id + "\"]");
        render(webConnection, editor, WidgetDao.getGroupWidget(id));
    }

    /**
     * POST widgetId, zindex: place a group widget (member list) that is not on the page.
     */
    public static void placeWidget(WebConnection webConnection) {
        Editor editor = getEditor(webConnection);

        if (editor == null) {
            return;
        }

        Widget widget = getItem(editor, HomeUtil.intParam(webConnection, "widgetId"), StickerType.GROUP_WIDGET);

        if (widget == null || widget.isPlaced() || isLimitReached(editor)) {
            webConnection.send("");
            return;
        }

        widget.setPosition(10, 10, zIndex(webConnection));
        widget.setPlaced(true);
        WidgetDao.saveGroupItem(widget);

        webConnection.headers().put("X-JSON", "[\"" + widget.getId() + "\"]");
        render(webConnection, editor, widget);
    }

    /**
     * POST stickerId: a sticker goes back to the inventory of the user who placed it.
     */
    public static void removeSticker(WebConnection webConnection) {
        Editor editor = getEditor(webConnection);

        if (editor == null) {
            return;
        }

        Widget sticker = getItem(editor, HomeUtil.intParam(webConnection, "stickerId"), StickerType.STICKER);

        if (sticker == null || !sticker.isPlaced()) {
            webConnection.send("");
            return;
        }

        WidgetDao.returnFromGroup(sticker.getId(), editor.group().getId());
        webConnection.send("SUCCESS");
    }

    /**
     * POST widgetId: take a group widget off the page (not the group info).
     */
    public static void removeWidget(WebConnection webConnection) {
        Editor editor = getEditor(webConnection);

        if (editor == null) {
            return;
        }

        Widget widget = getItem(editor, HomeUtil.intParam(webConnection, "widgetId"), StickerType.GROUP_WIDGET);

        if (widget == null || !widget.isPlaced() || widget.isWidget("groupinfowidget")) {
            webConnection.send("");
            return;
        }

        widget.setPosition(0, 0, 0);
        widget.setPlaced(false);
        WidgetDao.saveGroupItem(widget);
        webConnection.send("SUCCESS");
    }

    /**
     * POST widgetId/stickieId, skinId: change the skin of a widget or note on the page.
     */
    public static void setSkin(WebConnection webConnection, String idKey, String type, String cssPrefix) {
        Editor editor = getEditor(webConnection);

        if (editor == null) {
            return;
        }

        Widget widget = getItem(editor, HomeUtil.intParam(webConnection, idKey), type.equals("widget") ? StickerType.GROUP_WIDGET : StickerType.NOTE);

        if (widget == null || !widget.isPlaced()) {
            webConnection.send("");
            return;
        }

        widget.setSkinId(WidgetController.allowedSkin(editor.user(), HomeUtil.intParam(webConnection, "skinId")));
        WidgetDao.saveGroupItem(widget);

        webConnection.headers().put("X-JSON", "{\"id\":\"" + widget.getId() + "\",\"cssClass\":\"" + cssPrefix + widget.getSkin() + "\",\"type\":\"" + type + "\"}");
        render(webConnection, editor, widget);
    }

    /**
     * POST noteText, skin: place a note from the user's inventory on the page.
     */
    public static void placeNote(WebConnection webConnection) {
        Editor editor = getEditor(webConnection);

        if (editor == null) {
            return;
        }

        String text = SessionUtil.getRawPost(webConnection, "noteText");
        int skin = WidgetController.allowedSkin(editor.user(), HomeUtil.intParam(webConnection, "skin"));
        Widget note = WidgetDao.getWidgets(editor.user().getId()).stream().filter(w -> !w.isPlaced() && w.isType(StickerType.NOTE)).findFirst().orElse(null);

        if (note == null || text.length() > WidgetController.NOTE_MAX_LENGTH || isLimitReached(editor)
                || !WidgetDao.placeNote(note.getId(), editor.user().getId(), editor.group().getId(), text, skin, 20, 30, 1)) {
            webConnection.send("");
            return;
        }

        webConnection.headers().put("X-JSON", String.valueOf(note.getId()));
        render(webConnection, editor, WidgetDao.getGroupWidget(note.getId()));
    }

    /**
     * POST stickieId: delete a note on the page.
     */
    public static void deleteNote(WebConnection webConnection) {
        Editor editor = getEditor(webConnection);

        if (editor == null) {
            return;
        }

        Widget note = getItem(editor, HomeUtil.intParam(webConnection, "stickieId"), StickerType.NOTE);

        if (note == null || !note.isPlaced()) {
            webConnection.send("");
            return;
        }

        WidgetDao.deleteGroupItem(note.getId(), editor.group().getId());
        webConnection.send("SUCCESS");
    }

    /**
     * Group widgets for the widgets tab of the inventory (placed ones are shown disabled, not the group info).
     */
    public static List<Widget> getInventoryWidgets(PlayerDetails user) {
        return WidgetDao.getGroupWidgets(GroupsDao.getEditGroup(user.getId())).stream()
                .filter(w -> w.isType(StickerType.GROUP_WIDGET) && !w.isWidget("groupinfowidget")).toList();
    }

    private static Widget getItem(Editor editor, int id, StickerType type) {
        Widget widget = WidgetDao.getGroupWidget(id);
        return widget != null && widget.getGroupId() == editor.group().getId() && widget.isType(type) ? widget : null;
    }

    private static void render(WebConnection webConnection, Editor editor, Widget widget) {
        var template = widget.template(webConnection, editor.user());
        template.set("group", editor.group());
        template.render();
    }

    private static boolean isLimitReached(Editor editor) {
        return WidgetDao.getGroupWidgets(editor.group().getId()).stream().filter(Widget::isPlaced).count() >= GroupController.STICKER_LIMIT;
    }

    private static int zIndex(WebConnection webConnection) {
        int z = HomeUtil.intParam(webConnection, "zindex");
        return z < 0 || z > HomesController.MAX_Z ? 0 : z;
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(max, value));
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
