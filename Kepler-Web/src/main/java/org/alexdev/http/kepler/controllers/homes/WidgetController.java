package org.alexdev.http.kepler.controllers.homes;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.controllers.groups.GroupEditController;
import org.alexdev.http.kepler.dao.WidgetDao;
import org.alexdev.http.kepler.game.homes.Widget;
import org.alexdev.http.kepler.game.stickers.StickerManager;
import org.alexdev.http.kepler.game.stickers.StickerType;
import org.alexdev.http.kepler.util.BBCode;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.dao.mysql.MessengerDao;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.dao.mysql.RoomDao;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.player.PlayerRank;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Edit mode of the own home: place/remove stickers and widgets, skins, notes (note editor) and the link tool.
 * Every action needs a POST, a login and an active edit session, and only touches the user's own items. While the
 * user edits a group page the actions go to {@link GroupEditController}.
 */
public class WidgetController {
    public static final int NOTE_MAX_LENGTH = 500;

    /**
     * POST selectedStickerId, zindex: place a sticker from the inventory.
     */
    public static void placeSticker(WebConnection webConnection) {
        if (GroupEditController.isEditing(webConnection)) {
            GroupEditController.placeSticker(webConnection);
            return;
        }

        place(webConnection, HomeUtil.intParam(webConnection, "selectedStickerId"), StickerType.STICKER, 20, 30);
    }

    /**
     * POST widgetId, zindex: place a home widget from the inventory.
     */
    public static void placeWidget(WebConnection webConnection) {
        if (GroupEditController.isEditing(webConnection)) {
            GroupEditController.placeWidget(webConnection);
            return;
        }

        place(webConnection, HomeUtil.intParam(webConnection, "widgetId"), StickerType.HOME_WIDGET, 10, 10);
    }

    private static void place(WebConnection webConnection, int id, StickerType type, int x, int y) {
        PlayerDetails user = HomeUtil.getEditor(webConnection);

        if (user == null) {
            return;
        }

        List<Widget> widgets = WidgetDao.getWidgets(user.getId());
        Widget widget = widgets.stream().filter(w -> w.getId() == id && !w.isPlaced() && w.isType(type)).findFirst().orElse(null);

        if (widget == null || isLimitReached(user, widgets)) {
            webConnection.send("");
            return;
        }

        widget.setPosition(x, y, zIndex(webConnection));
        widget.setPlaced(true);
        WidgetDao.save(widget);

        webConnection.headers().put("X-JSON", "[\"" + widget.getId() + "\"]");
        widget.template(webConnection, user).render();
    }

    /**
     * POST stickerId: put a placed sticker back into the inventory.
     */
    public static void removeSticker(WebConnection webConnection) {
        if (GroupEditController.isEditing(webConnection)) {
            GroupEditController.removeSticker(webConnection);
            return;
        }

        remove(webConnection, HomeUtil.intParam(webConnection, "stickerId"), StickerType.STICKER);
    }

    /**
     * POST widgetId: put a placed widget back into the inventory (not the profile widget).
     */
    public static void removeWidget(WebConnection webConnection) {
        if (GroupEditController.isEditing(webConnection)) {
            GroupEditController.removeWidget(webConnection);
            return;
        }

        remove(webConnection, HomeUtil.intParam(webConnection, "widgetId"), StickerType.HOME_WIDGET);
    }

    private static void remove(WebConnection webConnection, int id, StickerType type) {
        PlayerDetails user = HomeUtil.getEditor(webConnection);

        if (user == null) {
            return;
        }

        Widget widget = getPlaced(user, id);

        if (widget == null || !widget.isType(type) || widget.isWidget("profilewidget")) {
            webConnection.send("");
            return;
        }

        widget.setPosition(0, 0, 0);
        widget.setPlaced(false);
        WidgetDao.save(widget);
        webConnection.send("SUCCESS");
    }

    /**
     * POST widgetId, skinId: change the skin of a placed widget.
     */
    public static void editWidget(WebConnection webConnection) {
        if (GroupEditController.isEditing(webConnection)) {
            GroupEditController.setSkin(webConnection, "widgetId", "widget", "w_skin_");
            return;
        }

        setSkin(webConnection, HomeUtil.intParam(webConnection, "widgetId"), "widget", "w_skin_");
    }

    /**
     * POST stickieId, skinId: change the skin of a placed note.
     */
    public static void editNote(WebConnection webConnection) {
        if (GroupEditController.isEditing(webConnection)) {
            GroupEditController.setSkin(webConnection, "stickieId", "stickie", "n_skin_");
            return;
        }

        setSkin(webConnection, HomeUtil.intParam(webConnection, "stickieId"), "stickie", "n_skin_");
    }

    private static void setSkin(WebConnection webConnection, int id, String type, String cssPrefix) {
        PlayerDetails user = HomeUtil.getEditor(webConnection);

        if (user == null) {
            return;
        }

        Widget widget = getPlaced(user, id);

        if (widget == null || !widget.isType(type.equals("widget") ? StickerType.HOME_WIDGET : StickerType.NOTE)) {
            webConnection.send("");
            return;
        }

        widget.setSkinId(allowedSkin(user, HomeUtil.intParam(webConnection, "skinId")));
        WidgetDao.save(widget);

        webConnection.headers().put("X-JSON", "{\"id\":\"" + widget.getId() + "\",\"cssClass\":\"" + cssPrefix + widget.getSkin() + "\",\"type\":\"" + type + "\"}");
        widget.template(webConnection, user).render();
    }

    /**
     * POST noteText, skin: the note editor dialog of the web store.
     */
    public static void noteEditor(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        var template = webConnection.template("homes/editor/noteeditor");
        template.set("noteText", limit(SessionUtil.getRawPost(webConnection, "noteText"), NOTE_MAX_LENGTH));
        template.set("skin", allowedSkin(user, HomeUtil.intParam(webConnection, "skin")));
        template.render();
    }

    /**
     * POST noteText, skin: preview of a note (escaped BBCode).
     */
    public static void notePreview(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        var template = webConnection.template("homes/editor/preview");
        template.set("skin", StickerManager.getSkin(allowedSkin(user, HomeUtil.intParam(webConnection, "skin"))));
        template.set("noteText", BBCode.format(HtmlUtil.escape(BBCode.normalise(limit(SessionUtil.getRawPost(webConnection, "noteText"), NOTE_MAX_LENGTH))), false));
        template.render();
    }

    /**
     * POST noteText, skin: place a note from the inventory with this text (max 500 characters).
     */
    public static void placeNote(WebConnection webConnection) {
        if (GroupEditController.isEditing(webConnection)) {
            GroupEditController.placeNote(webConnection);
            return;
        }

        PlayerDetails user = HomeUtil.getEditor(webConnection);

        if (user == null) {
            return;
        }

        String text = SessionUtil.getRawPost(webConnection, "noteText");
        int skin = allowedSkin(user, HomeUtil.intParam(webConnection, "skin"));
        List<Widget> widgets = WidgetDao.getWidgets(user.getId());
        Widget note = widgets.stream().filter(w -> !w.isPlaced() && w.isType(StickerType.NOTE)).findFirst().orElse(null);

        if (note == null || text.length() > NOTE_MAX_LENGTH || isLimitReached(user, widgets)
                || !WidgetDao.placeNote(note.getId(), user.getId(), 0, text, skin, 20, 30, 1)) {
            webConnection.send("");
            return;
        }

        webConnection.headers().put("X-JSON", String.valueOf(note.getId()));
        WidgetDao.getWidget(note.getId()).template(webConnection, user).render();
    }

    /**
     * POST stickieId: delete a placed note (notes do not go back to the inventory).
     */
    public static void deleteNote(WebConnection webConnection) {
        if (GroupEditController.isEditing(webConnection)) {
            GroupEditController.deleteNote(webConnection);
            return;
        }

        PlayerDetails user = HomeUtil.getEditor(webConnection);

        if (user == null) {
            return;
        }

        Widget widget = getPlaced(user, HomeUtil.intParam(webConnection, "stickieId"));

        if (widget == null || !widget.isType(StickerType.NOTE)) {
            webConnection.send("");
            return;
        }

        WidgetDao.delete(widget.getId(), user.getId());
        webConnection.send("SUCCESS");
    }

    /**
     * query, scope (1 = Habbos, 2 = rooms): link tool of the BBCode editor, 10 results.
     */
    public static void linkSearch(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        String query = HomeUtil.param(webConnection, "query").trim().toLowerCase();
        List<Map.Entry<String, Integer>> results = new ArrayList<>();
        String type = "habbo";

        if (!query.isEmpty() && query.length() <= 50) {
            if (HomeUtil.intParam(webConnection, "scope") == 2) {
                type = "room";
                RoomDao.querySearchRooms(query).stream().filter(room -> !room.getData().isHidden()).limit(10)
                        .forEach(room -> results.add(new AbstractMap.SimpleEntry<>(room.getData().getName(), room.getData().getId())));
            } else {
                MessengerDao.search(query).stream().limit(10)
                        .forEach(id -> results.add(new AbstractMap.SimpleEntry<>(PlayerDao.getName(id), id)));
            }
        }

        var template = webConnection.template("homes/editor/search");
        template.set("querySearch", results);
        template.set("type", type);
        template.render();
    }

    private static Widget getPlaced(PlayerDetails user, int id) {
        Widget widget = WidgetDao.getWidget(id);
        return widget != null && widget.getUserId() == user.getId() && widget.isPlaced() ? widget : null;
    }

    private static boolean isLimitReached(PlayerDetails user, List<Widget> widgets) {
        return widgets.stream().filter(Widget::isPlaced).count() >= HomeUtil.getStickerLimit(user);
    }

    /**
     * Skins 1-6 for everyone, 7/8 (HC) for club members, 9 (no skin) for rank 5+.
     */
    public static int allowedSkin(PlayerDetails user, int skin) {
        if (skin < 1 || skin > 9 || ((skin == 7 || skin == 8) && !user.hasClubSubscription())
                || (skin == 9 && user.getRank().getRankId() < PlayerRank.SUPERHOBBA.getRankId())) {
            return 1;
        }

        return skin;
    }

    private static int zIndex(WebConnection webConnection) {
        int z = HomeUtil.intParam(webConnection, "zindex");
        return z < 0 || z > HomesController.MAX_Z ? 0 : z;
    }

    private static String limit(String text, int length) {
        return text.length() > length ? text.substring(0, length) : text;
    }
}
