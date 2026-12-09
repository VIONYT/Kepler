package org.alexdev.http.kepler.controllers.homes;

import io.netty.handler.codec.http.HttpResponseStatus;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.util.config.Settings;
import org.alexdev.http.kepler.controllers.groups.GroupEditController;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.dao.HomesDao;
import org.alexdev.http.kepler.dao.WidgetDao;
import org.alexdev.http.kepler.game.homes.HomeProfile;
import org.alexdev.http.kepler.game.homes.Widget;
import org.alexdev.http.kepler.game.stickers.StickerCategory;
import org.alexdev.http.kepler.game.stickers.StickerManager;
import org.alexdev.http.kepler.game.stickers.StickerProduct;
import org.alexdev.http.kepler.game.stickers.StickerType;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * User homes (/home/{name}, /home/{id}/id): viewing, the edit session, saving the layout and the inventory.
 */
public class HomesController {
    public static final String DEFAULT_BACKGROUND = "bg_pattern_abstract2";
    public static final int MAX_X = 1000;
    public static final int MAX_Y = 1400;
    public static final int MAX_Z = 10000;

    private static final Pattern HOME_PATH = Pattern.compile("/home/([^/]+?)(/id)?/?");

    // The home of a user who never edited it: placed items {data, type, x, y, z, skin, note text} and inventory widgets
    private static final List<Object[]> DEFAULT_ITEMS = List.of(
            new Object[] { "profilewidget", StickerType.HOME_WIDGET, 455, 27, 129, 1, "" },
            new Object[] { "roomswidget", StickerType.HOME_WIDGET, 440, 321, 177, 1, "" },
            new Object[] { "highscoreswidget", StickerType.HOME_WIDGET, 383, 491, 179, 6, "" },
            new Object[] { "paper_clip_1", StickerType.STICKER, 183, 371, 171, 1, "" },
            new Object[] { "needle_3", StickerType.STICKER, 109, 19, 134, 1, "" },
            new Object[] { "sticker_spaceduck", StickerType.STICKER, 281, 346, 150, 1, "" },
            new Object[] { "stickienote", StickerType.NOTE, 56, 229, 151, 2, "Welcome to a brand new Habbo Home page!\n" +
                    "This is the place where you can express yourself with a wild and unique variety of stickers, notes and widgets " +
                    "and showcase your Habbo rooms! To start editing just click the edit button.\n" },
            new Object[] { "stickienote", StickerType.NOTE, 110, 409, 170, 5, "Where are my friends?\n" +
                    "To add your buddy list to your page click edit and look in your widgets inventory. After placing it on the page " +
                    "you can move it all over the place and even change how it looks. Go on!" },
            new Object[] { "stickienote", StickerType.NOTE, 125, 38, 131, 4, "Remember!\n" +
                    "Posting personal information about yourself or your friends, including addresses, phone numbers or email, and " +
                    "getting round the filter will result in your note being deleted.\n" });
    private static final List<String> DEFAULT_INVENTORY_WIDGETS = List.of("guestbookwidget", "badgeswidget", "friendswidget", "ratingwidget");

    /**
     * View a home. Hidden homes (profile_visible = 0, banned owner) are 404 except for staff and the owner.
     */
    public static void home(WebConnection webConnection) {
        var matcher = HOME_PATH.matcher(webConnection.getRouteRequest());
        PlayerDetails owner = null;

        if (matcher.matches()) {
            String name = URLDecoder.decode(matcher.group(1).replace("+", "%2B"), StandardCharsets.UTF_8);

            if (matcher.group(2) == null) {
                owner = PlayerDao.getDetails(name);
            } else if (name.matches("\\d{1,9}")) {
                owner = PlayerDao.getDetails(Integer.parseInt(name));
            }
        }

        var template = webConnection.template("home");
        PlayerDetails viewer = (PlayerDetails) template.get("playerDetails");
        HomeProfile profile = owner == null ? null : HomesDao.getProfile(owner.getId());

        if (!HomeUtil.isHomeVisible(owner, profile, viewer)) {
            webConnection.send(Settings.getInstance().getDefaultResponses().getResponse(HttpResponseStatus.NOT_FOUND, webConnection));
            return;
        }

        boolean isOwner = viewer != null && viewer.getId() == owner.getId();
        boolean editMode = isOwner && HomesDao.hasEditSession(owner.getId());
        String background = HomesDao.getBackground(owner.getId());

        List<Widget> widgets = WidgetDao.getWidgets(owner.getId());
        List<Widget> stickers = background == null ? getDefaultWidgets(owner.getId()) : widgets.stream().filter(Widget::isPlaced).toList();

        Widget guestbook = widgets.stream().filter(w -> w.isWidget("guestbookwidget")).findFirst().orElse(null);

        if (isOwner) {
            webConnection.session().set("page", "me");
        }

        template.set("user", owner);
        template.set("profile", profile);
        template.set("editMode", editMode);
        template.set("stickers", stickers);
        template.set("background", background == null ? DEFAULT_BACKGROUND : background);
        template.set("stickerLimit", HomeUtil.getStickerLimit(owner));
        template.set("guestbookSetting", guestbook != null ? guestbook.getGuestbookState() : "public");
        template.render();
    }

    /**
     * POST: start editing the own home (creates the default home on the first edit).
     */
    public static void startEditing(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        if (HomesDao.create(user.getId())) {
            createDefaultHome(user.getId());
        }

        GroupsDao.endEditSession(user.getId());
        HomesDao.startEditSession(user.getId());
        webConnection.redirect(homeUrl(user));
    }

    /**
     * POST: stop editing without saving the positions (placed/removed items stay as they are).
     */
    public static void cancelEditing(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        HomesDao.endEditSession(user.getId());
        webConnection.redirect(homeUrl(user));
    }

    /**
     * POST background ("id:..."), stickers, widgets, stickienotes ("id:x,y,z/id:x,y,z"): save the layout of the own
     * home and end the edit session. Only the user's own placed items are moved.
     */
    public static void save(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getEditor(webConnection);

        if (user == null) {
            return;
        }

        List<Widget> widgets = WidgetDao.getWidgets(user.getId());
        String background = HomeUtil.param(webConnection, "background");

        if (!background.isEmpty()) {
            int backgroundId = parseInt(background.split(":")[0]);

            widgets.stream().filter(w -> w.getId() == backgroundId && w.isType(StickerType.BACKGROUND)).findFirst()
                    .ifPresent(w -> HomesDao.saveBackground(user.getId(), w.getProduct().getData()));
        }

        for (String key : List.of("stickers", "widgets", "stickienotes")) {
            for (String item : HomeUtil.param(webConnection, key).split("/")) {
                String[] data = item.split("[:,]");

                if (data.length != 4) {
                    continue;
                }

                int id = parseInt(data[0]);

                widgets.stream().filter(w -> w.getId() == id && w.isPlaced()).findFirst().ifPresent(w -> {
                    w.setPosition(clamp(parseInt(data[1]), MAX_X), clamp(parseInt(data[2]), MAX_Y), clamp(parseInt(data[3]), MAX_Z));
                    WidgetDao.save(w);
                });
            }
        }

        HomesDao.endEditSession(user.getId());
        webConnection.send("<script language=\"JavaScript\" type=\"text/javascript\">\nwaitAndGo(" +
                HtmlUtil.jsonString(GameConfiguration.getInstance().getString("site.path") + homeUrl(user)) + ");\n</script>\n");
    }

    /**
     * The inventory dialog (stickers tab), with the web store categories.
     */
    public static void inventory(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        List<Widget> widgets = getInventory(user, StickerType.STICKER);
        Widget first = widgets.isEmpty() ? null : widgets.get(0);

        webConnection.headers().put("X-JSON", "[[\"Inventory\",\"Web Store\"]," + (first == null ? "[\"\",\"\",\"\",\"Stickers\",null,1]"
                : "[" + HtmlUtil.jsonString(first.getProduct().getCssClass()) + "," + HtmlUtil.jsonString(first.getProduct().getData()) + ","
                + HtmlUtil.jsonString(first.getProduct().getName()) + ",\"Stickers\",null,1]") + "]");

        var template = webConnection.template("homes/inventory/inventory");
        template.set("stickerCategories", StickerManager.getCategories(user.getRank().getRankId(), StickerCategory.STICKER_CATEGORY_TYPE));
        template.set("backgroundCategories", StickerManager.getCategories(user.getRank().getRankId(), StickerCategory.BACKGROUND_CATEGORY_TYPE));
        template.set("widgets", widgets);
        template.set("emptyBoxes", emptyBoxes(widgets.size(), 4));
        template.render();
    }

    /**
     * Inventory items of one tab: type = stickers, backgrounds, notes or widgets (all home widgets, placed ones
     * are shown disabled; the profile widget cannot be removed).
     */
    public static void inventoryItems(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        StickerType type = getInventoryType(HomeUtil.param(webConnection, "type"));
        var template = webConnection.template("homes/inventory/inventory_items");

        if (type == StickerType.HOME_WIDGET) {
            template.set("widgetMode", true);
            template.set("widgets", GroupEditController.isEditing(webConnection) ? GroupEditController.getInventoryWidgets(user)
                    : WidgetDao.getWidgets(user.getId()).stream().filter(w -> w.isType(StickerType.HOME_WIDGET) && !w.isWidget("profilewidget")).toList());
            template.set("emptyBoxes", List.of());
        } else {
            List<Widget> widgets = type == null ? List.of() : getInventory(user, type);
            template.set("widgetMode", false);
            template.set("widgets", widgets);
            template.set("emptyBoxes", emptyBoxes(widgets.size(), 4));
        }

        template.render();
    }

    /**
     * Preview of an inventory item (X-JSON for the place button).
     */
    public static void inventoryPreview(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        int itemId = HomeUtil.intParam(webConnection, "itemId");
        StickerType type = getInventoryType(HomeUtil.param(webConnection, "type"));
        List<Widget> items = type == StickerType.HOME_WIDGET && GroupEditController.isEditing(webConnection)
                ? GroupEditController.getInventoryWidgets(user) : WidgetDao.getWidgets(user.getId());
        Widget widget = items.stream()
                .filter(w -> w.getId() == itemId && type != null && (w.isType(type) || type == StickerType.HOME_WIDGET && w.isType(StickerType.GROUP_WIDGET))
                        && (type == StickerType.HOME_WIDGET || !w.isPlaced()))
                .findFirst().orElse(null);

        String json = "[\"\",\"\",\"\",\"Sticker\",null,1]";

        if (widget != null) {
            StickerProduct product = widget.getProduct();
            String css = HtmlUtil.jsonString(product.getCssClass());

            json = switch (type) {
                case STICKER -> "[" + css + "," + HtmlUtil.jsonString(product.getData()) + "," + HtmlUtil.jsonString(product.getName()) + ",\"Sticker\",null,1]";
                case BACKGROUND -> "[" + css + "," + HtmlUtil.jsonString("b_" + product.getData()) + "," + HtmlUtil.jsonString(product.getName()) + ",\"Background\",null,1]";
                case NOTE -> "[\"commodity_stickienote_pre\",null,\"Notes\",\"WebCommodity\",null,1]";
                default -> "[" + css + ",null,\"\",\"Widget\",\"true\",1]";
            };
        }

        webConnection.headers().put("X-JSON", json);
        webConnection.template("homes/inventory/inventory_preview").render();
    }

    /**
     * The placed items of a home that was never edited (not stored, ids are only used in the page).
     */
    private static List<Widget> getDefaultWidgets(int userId) {
        List<Widget> widgets = new ArrayList<>();

        for (Object[] item : DEFAULT_ITEMS) {
            StickerProduct product = StickerManager.getProductByData((String) item[0], (StickerType) item[1]);

            if (product != null) {
                widgets.add(new Widget(widgets.size() + 1, userId, (int) item[2], (int) item[3], (int) item[4], product.getId(),
                        (int) item[5], (String) item[6], true, ""));
            }
        }

        return widgets;
    }

    private static void createDefaultHome(int userId) {
        for (Widget widget : getDefaultWidgets(userId)) {
            WidgetDao.create(userId, widget.getX(), widget.getY(), widget.getZ(), widget.getSkinId(), widget.getStickerId(), widget.getText(), true);
        }

        for (String data : DEFAULT_INVENTORY_WIDGETS) {
            StickerProduct product = StickerManager.getProductByData(data, StickerType.HOME_WIDGET);

            if (product != null) {
                WidgetDao.create(userId, 0, 0, 0, 1, product.getId(), "", false);
            }
        }
    }

    private static List<Widget> getInventory(PlayerDetails user, StickerType type) {
        return Widget.stack(WidgetDao.getWidgets(user.getId()).stream().filter(w -> !w.isPlaced() && w.isType(type)).toList());
    }

    private static StickerType getInventoryType(String type) {
        return switch (type.toLowerCase()) {
            case "stickers" -> StickerType.STICKER;
            case "backgrounds" -> StickerType.BACKGROUND;
            case "notes" -> StickerType.NOTE;
            case "widgets" -> StickerType.HOME_WIDGET;
            default -> null;
        };
    }

    /**
     * Empty boxes after the items: fill the first 20 boxes, then up to the end of the row.
     */
    public static List<Integer> emptyBoxes(int items, int perRow) {
        int boxes = items < 20 ? 20 - items : (perRow - items % perRow) % perRow;
        return Collections.nCopies(boxes, 0);
    }

    /**
     * The id URL: name URLs cannot carry '?' (allowed in v14 names), duckHTTPD decodes the URI before it cuts the query.
     */
    public static String homeUrl(PlayerDetails user) {
        return "/home/" + user.getId() + "/id";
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
