package org.alexdev.http.kepler.controllers.groups;

import io.netty.handler.codec.http.HttpResponseStatus;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.duckhttpd.util.config.Settings;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.dao.HomesDao;
import org.alexdev.http.kepler.dao.WidgetDao;
import org.alexdev.http.kepler.game.groups.CmsGroup;
import org.alexdev.http.kepler.game.homes.Widget;
import org.alexdev.http.kepler.util.GroupUtil;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.kepler.dao.mysql.RoomDao;
import org.alexdev.kepler.game.groups.GroupMember;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.room.Room;
import org.alexdev.kepler.util.DateUtil;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Group pages: /groups/{alias} or /groups/{id}/id (front page with widgets), the forum below it
 * (/discussions[/page/{n}], /discussions/{topic}/id[/page/{n}], see {@link DiscussionController}), the edit mode of
 * the front page and the member widget.
 */
public class GroupController {
    public static final int STICKER_LIMIT = 200;

    // /groups/{alias | id/id}[/discussions[/page/{n} | /{topic}/id[/page/{n}]]]
    private static final Pattern GROUP_PATH = Pattern.compile("/groups/([^/]+?)(/id)?(/discussions(?:/page/(\\d{1,9})|/(\\d{1,9})/id(?:/page/(\\d{1,9}))?)?)?/?");

    /**
     * All page views below /groups/. A group with an alias is always shown under its alias.
     */
    public static void route(WebConnection webConnection) {
        Matcher matcher = GROUP_PATH.matcher(webConnection.getRouteRequest());
        CmsGroup group = null;

        if (matcher.matches()) {
            String key = matcher.group(1);

            if (matcher.group(2) != null) {
                group = key.matches("\\d{1,9}") ? GroupsDao.get(Integer.parseInt(key)) : null;

                if (group != null && !group.getAlias().isEmpty()) {
                    String suffix = matcher.group(3) == null ? "" : matcher.group(3);
                    webConnection.redirect(group.getPath() + suffix);
                    return;
                }
            } else if (key.matches("[a-zA-Z0-9]{1,30}")) {
                group = GroupsDao.getByAlias(key);
            }
        }

        if (group == null) {
            notFound(webConnection);
            return;
        }

        if (matcher.group(3) == null) {
            view(webConnection, group);
        } else if (matcher.group(5) == null) {
            DiscussionController.topics(webConnection, group, GroupUtil.page(matcher.group(4)));
        } else {
            DiscussionController.topic(webConnection, group, Integer.parseInt(matcher.group(5)), GroupUtil.page(matcher.group(6)));
        }
    }

    private static void view(WebConnection webConnection, CmsGroup group) {
        var template = webConnection.template("groups");
        PlayerDetails viewer = (PlayerDetails) template.get("playerDetails");
        int viewerId = viewer == null ? 0 : viewer.getId();
        boolean editMode = viewer != null && GroupsDao.getEditGroup(viewerId) == group.getId();

        List<Widget> stickers = WidgetDao.getGroupWidgets(group.getId()).stream().filter(Widget::isPlaced).toList();
        Widget guestbook = stickers.stream().filter(w -> w.isWidget("guestbookwidget")).findFirst().orElse(null);

        appendGroup(template, group, viewer);
        template.set("editMode", editMode);
        template.set("stickers", stickers);
        template.set("stickerLimit", STICKER_LIMIT);
        template.set("guestbookSetting", guestbook != null ? guestbook.getGuestbookState() : "public");
        template.set("tags", GroupsDao.getTags(group.getId()));

        if (editMode) {
            template.set("expireMinutes", Math.max(0, (GroupsDao.getEditExpire(viewerId) - DateUtil.getCurrentTimeSeconds()) / 60));
        }

        Room room = group.getRoomId() > 0 ? RoomDao.getRoomById(group.getRoomId()) : null;

        if (room != null) {
            template.set("room", room);
        }

        template.render();
    }

    /**
     * Values every group page needs: group, the viewer's membership (hasMember, groupMember, isFavourite).
     */
    static GroupMember appendGroup(Template template, CmsGroup group, PlayerDetails viewer) {
        GroupMember member = viewer == null ? null : group.getMember(viewer.getId());

        template.set("group", group);
        template.set("hasMember", member != null);
        template.set("groupMember", member);
        template.set("isFavourite", member != null && viewer.getFavouriteGroupId() == group.getId());
        template.set("editMode", false);
        return member;
    }

    /**
     * POST: a group owner or admin starts editing the front page (ends an edit session of their home).
     */
    public static void startEditing(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        String[] path = webConnection.getRouteRequest().split("/");
        CmsGroup group = path[path.length - 1].matches("\\d{1,9}") ? GroupsDao.get(Integer.parseInt(path[path.length - 1])) : null;

        if (group == null || !group.hasAdministrator(user.getId())) {
            webConnection.redirect("/");
            return;
        }

        HomesDao.endEditSession(user.getId());
        GroupsDao.startEditSession(user.getId(), group.getId());
        webConnection.redirect(group.getPath());
    }

    /**
     * POST: stop editing without saving the positions (placed/removed items stay as they are).
     */
    public static void cancelEditing(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        CmsGroup group = GroupsDao.get(GroupsDao.getEditGroup(user.getId()));
        GroupsDao.endEditSession(user.getId());
        webConnection.redirect(group == null ? "/me" : group.getPath());
    }

    /**
     * widgetId, pageNumber, searchString: a page of the member widget.
     */
    public static void memberPaging(WebConnection webConnection) {
        Widget widget = WidgetDao.getGroupWidget(HomeUtil.intParam(webConnection, "widgetId"));
        CmsGroup group = widget == null || !widget.isPlaced() || !widget.isWidget("memberwidget") ? null : GroupsDao.get(widget.getGroupId());

        if (group == null) {
            webConnection.send("");
            return;
        }

        String search = HomeUtil.param(webConnection, "searchString");
        int members = widget.countMembers(search);
        int pages = Math.max(1, (members + Widget.MEMBERS_PER_PAGE - 1) / Widget.MEMBERS_PER_PAGE);
        int page = Math.min(pages, Math.max(1, HomeUtil.intParam(webConnection, "pageNumber")));

        var template = webConnection.template("homes/widget/habblet/membersearchpaging");
        template.set("sticker", widget);
        template.set("group", group);
        template.set("members", members);
        template.set("pages", pages);
        template.set("currentPage", page);
        template.set("membersList", widget.getMembers(search, page));
        template.render();
    }

    /**
     * groupId: info box of a group (groups widget, hot groups).
     */
    public static void groupInfo(WebConnection webConnection) {
        CmsGroup group = GroupUtil.getGroup(webConnection);

        if (group == null) {
            webConnection.send("");
            return;
        }

        var template = webConnection.template("homes/widget/habblet/groupinfo");
        template.set("group", group);
        template.render();
    }

    static void notFound(WebConnection webConnection) {
        webConnection.send(Settings.getInstance().getDefaultResponses().getResponse(HttpResponseStatus.NOT_FOUND, webConnection));
    }
}
