package org.alexdev.http.kepler.controllers.groups;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.AccountDao;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.game.groups.CmsGroup;
import org.alexdev.http.kepler.game.stickers.StickerManager;
import org.alexdev.http.kepler.game.stickers.StickerProduct;
import org.alexdev.http.kepler.game.stickers.StickerType;
import org.alexdev.http.kepler.util.GroupUtil;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.http.kepler.util.RconUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.dao.mysql.RoomDao;
import org.alexdev.kepler.dao.mysql.TransactionDao;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.server.rcon.messages.RconHeader;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Group purchase dialog (GroupPurchase on /me) and the owner's group settings, badge and deletion dialogs.
 */
public class GroupHabbletController {
    public static final int NAME_LENGTH = 30;
    public static final int DESCRIPTION_LENGTH = 255;
    public static final int ALIAS_LENGTH = 30;
    public static final int BADGE_LENGTH = 100;

    // Widgets of a new group page: {data, x, y, z, placed} (the trax player is not ported)
    private static final List<Object[]> DEFAULT_WIDGETS = List.of(
            new Object[] { "guestbookwidget", 40, 34, 6, 1 },
            new Object[] { "groupinfowidget", 433, 40, 3, 1 },
            new Object[] { "memberwidget", 0, 0, 0, 0 });

    public static int getCost() {
        return Math.max(0, GameConfiguration.getInstance().getInteger("group.purchase.cost"));
    }

    /**
     * The purchase form, or the "not enough credits" message.
     */
    public static void createForm(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        boolean inHotel = getCost() > 0 && AccountDao.isInHotel(user.getId());
        var template = webConnection.template(inHotel || user.getCredits() < getCost() ? "groups/habblet/purchase_result_error" : "groups/habblet/group_create_form");
        template.set("groupCost", getCost());
        template.set("inHotel", inHotel);
        template.render();
    }

    /**
     * POST name: confirmation step.
     */
    public static void purchaseConfirmation(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        String name = singleLine(SessionUtil.getRawPost(webConnection, "name"));

        if (name.isEmpty() || name.length() > NAME_LENGTH) {
            webConnection.send("");
            return;
        }

        var template = webConnection.template("groups/habblet/purchase_confirmation");
        template.set("groupName", name);
        template.set("groupCost", getCost());
        template.render();
    }

    /**
     * POST name, description: buy the group. The credits are taken in the same transaction that creates the group,
     * logged in users_transactions and the game client gets the new balance (RCON refresh_credits).
     */
    public static void purchase(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        String name = singleLine(SessionUtil.getRawPost(webConnection, "name"));
        String description = text(SessionUtil.getRawPost(webConnection, "description"));
        List<int[]> widgets = new ArrayList<>();

        for (Object[] widget : DEFAULT_WIDGETS) {
            StickerProduct product = StickerManager.getProductByData((String) widget[0], StickerType.GROUP_WIDGET);

            if (product != null) {
                widgets.add(new int[] { product.getId(), (int) widget[1], (int) widget[2], (int) widget[3], (int) widget[4] });
            }
        }

        int cost = getCost();
        int groupId = name.isEmpty() || name.length() > NAME_LENGTH || description.length() > DESCRIPTION_LENGTH
                ? 0 : GroupsDao.purchase(user.getId(), cost, name, description, widgets);

        if (groupId == 0) {
            var template = webConnection.template("groups/habblet/purchase_result_error");
            template.set("inHotel", cost > 0 && AccountDao.isInHotel(user.getId()));
            template.render();
            return;
        }

        TransactionDao.createTransaction(user.getId(), "0", "0", 1, "Group purchase: " + name, cost, 0, true);

        if (cost > 0) {
            RconUtil.sendCommand(RconHeader.REFRESH_CREDITS, Map.of("userId", user.getId()));
        }

        var template = webConnection.template("groups/habblet/purchase_ajax");
        template.set("groupName", name);
        template.set("groupId", groupId);
        template.set("deductedCredits", PlayerDao.getDetails(user.getId()).getCredits());
        template.render();
    }

    /**
     * POST groupId: the settings dialog (owner only).
     */
    public static void settings(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : getOwnedGroup(webConnection, user);

        if (group == null) {
            return;
        }

        var template = webConnection.template("groups/habblet/group_settings");
        template.set("group", group);
        template.set("selected" + group.getGroupType() + "GroupType", " checked=\"checked\"");
        template.set("selected" + group.getForumType() + "ForumType", " checked=\"checked\"");
        template.set("selected" + group.getForumPermission() + "ForumPermissionType", " checked=\"checked\"");
        template.set("charactersLeft", Math.max(0, DESCRIPTION_LENGTH - group.getDescription().length()));
        var linkable = GroupsDao.getLinkableRoomIds(user.getId(), group.getId());
        template.set("rooms", RoomDao.getRoomsByUserId(user.getId()).stream().filter(room -> linkable.contains(room.getId())).toList());
        template.render();
    }

    /**
     * POST url: preview of the alias.
     */
    public static void checkUrl(WebConnection webConnection) {
        if (HomeUtil.getPostUser(webConnection) == null) {
            return;
        }

        String alias = HomeUtil.param(webConnection, "url");
        String message = isValidAlias(alias) ? (GroupsDao.aliasExists(alias) ? "This group alias is already taken." : null)
                : "The group alias may only contain letters and numbers (max. 30).";

        if (message != null) {
            webConnection.send(message);
            return;
        }

        var template = webConnection.template("groups/habblet/check_group_url");
        template.set("url", alias);
        template.render();
    }

    /**
     * POST groupId, name, description, type, url, forumType, newTopicPermission, roomId: save the settings (owner).
     * The alias can only be set once, the room must be the owner's and not belong to another group.
     */
    public static void updateSettings(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : getOwnedGroup(webConnection, user);

        if (group == null) {
            return;
        }

        String name = singleLine(SessionUtil.getRawPost(webConnection, "name"));
        String description = text(SessionUtil.getRawPost(webConnection, "description"));
        String alias = HomeUtil.param(webConnection, "url").trim();
        int type = HomeUtil.intParam(webConnection, "type");
        int forumType = HomeUtil.intParam(webConnection, "forumType");
        int topicPermission = HomeUtil.intParam(webConnection, "newTopicPermission");
        String message = "Editing group settings successful";

        if (name.isEmpty() || name.length() > NAME_LENGTH || description.length() > DESCRIPTION_LENGTH) {
            message = "The group name must have 1-30 characters and the description up to 255 characters.";
        } else {
            group.setName(name);
            group.setDescription(description);

            if (group.getGroupType() != CmsGroup.TYPE_LARGE && type >= CmsGroup.TYPE_OPEN && type <= CmsGroup.TYPE_LARGE) {
                group.setGroupType(type);
            }

            group.setForumType(forumType == CmsGroup.FORUM_PRIVATE ? CmsGroup.FORUM_PRIVATE : CmsGroup.FORUM_PUBLIC);
            group.setForumPermission(topicPermission >= CmsGroup.TOPICS_EVERYONE && topicPermission <= CmsGroup.TOPICS_ADMINS
                    ? topicPermission : CmsGroup.TOPICS_EVERYONE);

            if (group.getAlias().isEmpty() && !alias.isEmpty()) {
                if (isValidAlias(alias) && !GroupsDao.aliasExists(alias)) {
                    group.setAlias(alias);
                } else {
                    message = "The group alias is invalid or already taken, the other settings were saved.";
                }
            }

            int roomId = HomeUtil.intParam(webConnection, "roomId");
            if (GroupsDao.linkRoom(group.getId(), user.getId(), roomId)) {
                group.setRoomId(roomId);
            } else {
                message = "That room can not be linked to this group, the other settings were saved.";
            }

            GroupsDao.saveSettings(group);
            GroupUtil.refreshGroup(group.getId());
        }

        var template = webConnection.template("groups/habblet/update_group_settings");
        template.set("group", group);
        template.set("message", message);
        template.render();
    }

    /**
     * POST groupId: the badge editor (owner).
     */
    public static void showBadgeEditor(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : getOwnedGroup(webConnection, user);

        if (group == null) {
            return;
        }

        var template = webConnection.template("groups/habblet/show_badge_editor");
        template.set("group", group);
        template.render();
    }

    /**
     * POST groupId, code: save the badge code (letters and digits only, e.g. b0503Xs09114s05013s05015).
     */
    public static void updateBadge(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : getOwnedGroup(webConnection, user);

        if (group == null) {
            return;
        }

        String badge = HomeUtil.param(webConnection, "code").trim();

        if (badge.matches("[a-zA-Z0-9]{1," + BADGE_LENGTH + "}")) {
            GroupsDao.saveBadge(group.getId(), badge);
            GroupUtil.refreshGroup(group.getId());
        }

        webConnection.redirect(group.getPath());
    }

    /**
     * POST groupId: confirmation of the deletion (owner).
     */
    public static void confirmDelete(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : getOwnedGroup(webConnection, user);

        if (group == null) {
            return;
        }

        var template = webConnection.template("groups/habblet/confirm_delete_group");
        template.set("group", group);
        template.render();
    }

    /**
     * POST groupId: delete the group (owner). The game server drops it from online members and their favourite badge.
     */
    public static void delete(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : getOwnedGroup(webConnection, user);

        if (group == null) {
            return;
        }

        List<Integer> favouriteUsers = GroupsDao.getFavouriteUsers(group.getId());
        GroupsDao.delete(group.getId());

        GroupUtil.groupDeleted(group.getId());
        favouriteUsers.forEach(GroupUtil::refreshPermissions);

        webConnection.template("groups/habblet/delete_group").render();
    }

    private static CmsGroup getOwnedGroup(WebConnection webConnection, PlayerDetails user) {
        CmsGroup group = GroupUtil.getGroup(webConnection);

        if (group == null || group.getOwnerId() != user.getId()) {
            webConnection.send("");
            return null;
        }

        return group;
    }

    private static boolean isValidAlias(String alias) {
        return alias.matches("[a-zA-Z0-9]{1," + ALIAS_LENGTH + "}") && !alias.equalsIgnoreCase("actions");
    }

    /**
     * Group names go to the v14 client (GROUP_INFO): no control characters, which would break the protocol.
     */
    private static String singleLine(String text) {
        return text.replaceAll("[\\x00-\\x1F\\x7F]", " ").trim();
    }

    private static String text(String text) {
        return text.replaceAll("[\\x00-\\x09\\x0B\\x0C\\x0E-\\x1F\\x7F]", " ").trim();
    }
}
