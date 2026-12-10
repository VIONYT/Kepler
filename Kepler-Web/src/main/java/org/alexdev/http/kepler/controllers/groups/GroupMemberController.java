package org.alexdev.http.kepler.controllers.groups;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.game.groups.CmsGroup;
import org.alexdev.http.kepler.util.GroupUtil;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.kepler.dao.mysql.GroupMemberDao;
import org.alexdev.kepler.game.groups.GroupMember;
import org.alexdev.kepler.game.groups.GroupMemberRank;
import org.alexdev.kepler.game.player.PlayerDetails;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Joining and leaving groups, the member management of owners and admins and the favourite group.
 * Every change makes the game server reload the user's groups (RCON refreshgroupperms), so the badge in rooms follows.
 */
public class GroupMemberController {
    public static final int MEMBERLIST_PER_PAGE = 12;
    public static final int MAX_TARGETS = 100;

    /**
     * POST groupId: join an open or large group, or request membership of an exclusive group. Closed groups refuse.
     */
    public static void join(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : GroupUtil.getGroup(webConnection);

        if (group == null || group.getGroupType() == CmsGroup.TYPE_CLOSED || group.isMember(user.getId()) || group.isPendingMember(user.getId())) {
            webConnection.send("");
            return;
        }

        boolean pending = group.getGroupType() == CmsGroup.TYPE_EXCLUSIVE;

        if (!GroupsDao.addMember(user.getId(), group.getId(), pending)) {
            webConnection.send("");
            return;
        }

        if (!pending) {
            GroupUtil.refreshPermissions(user.getId());
        }

        webConnection.template(pending ? "groups/member/member_added_request" : "groups/member/member_added").render();
    }

    public static void confirmLeave(WebConnection webConnection) {
        if (HomeUtil.getUser(webConnection) != null) {
            webConnection.template("groups/member/confirm_leave").render();
        }
    }

    /**
     * POST groupId: leave a group (or withdraw a request). The owner can not leave, only delete the group.
     */
    public static void leave(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : GroupUtil.getGroup(webConnection);

        if (group == null) {
            return;
        }

        if (GroupsDao.removeMember(user.getId(), group.getId())) {
            GroupsDao.resetFavourite(user.getId(), group.getId());
            GroupUtil.refreshPermissions(user.getId());
        }

        var template = webConnection.template("groups/member/leave");
        template.set("groupId", group.getId());
        template.render();
    }

    /**
     * POST groupId, pageNumber, pending: the member management list (admins). The tab titles go in X-JSON.
     */
    public static void memberlist(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : GroupUtil.getGroup(webConnection);
        GroupMember self = group == null ? null : group.getMember(user.getId());

        if (!CmsGroup.isAdmin(self)) {
            webConnection.send("");
            return;
        }

        boolean pending = HomeUtil.param(webConnection, "pending").equalsIgnoreCase("true");
        int pendingMembers = GroupsDao.countMembers(group, true, "");
        int members = GroupsDao.countMembers(group, false, "");
        int pages = Math.max(1, (int) Math.ceil((pending ? pendingMembers : members) / (double) MEMBERLIST_PER_PAGE));
        int page = Math.min(pages, GroupUtil.page(HomeUtil.param(webConnection, "pageNumber")));

        webConnection.headers().put("X-JSON", "{\"pending\":\"Pending members (" + pendingMembers + ")\",\"members\":\"Members (" + members + ")\"}");

        var template = webConnection.template("groups/memberlist");
        template.set("pages", pages);
        template.set("memberList", GroupsDao.getMembers(group, pending, "", page, MEMBERLIST_PER_PAGE));
        template.set("currentPage", page);
        template.set("selfMember", self);
        template.set("group", group);
        template.render();
    }

    /**
     * The confirmation dialogs of the batch actions: they only show the number of selected users.
     */
    public static void confirm(WebConnection webConnection, String action) {
        if (HomeUtil.getUser(webConnection) == null) {
            return;
        }

        var template = webConnection.template("groups/member/confirm_" + action);
        template.set("targetIds", getTargets(webConnection).size());

        if (action.equals("accept")) {
            CmsGroup group = GroupUtil.getGroup(webConnection);
            template.set("groupName", group == null ? "" : group.getName());
        }

        template.render();
    }

    public static void confirmGiveRights(WebConnection webConnection) {
        confirm(webConnection, "give_rights");
    }

    public static void confirmRevokeRights(WebConnection webConnection) {
        confirm(webConnection, "revoke_rights");
    }

    public static void confirmRemove(WebConnection webConnection) {
        confirm(webConnection, "remove");
    }

    public static void confirmAccept(WebConnection webConnection) {
        confirm(webConnection, "accept");
    }

    public static void confirmDecline(WebConnection webConnection) {
        confirm(webConnection, "decline");
    }

    /**
     * POST groupId, targetIds: members become admins (owner only).
     */
    public static void giveRights(WebConnection webConnection) {
        batch(webConnection, true, (group, self, targetId) -> GroupsDao.setRank(targetId, group.getId(), GroupMemberRank.ADMINISTRATOR));
    }

    /**
     * POST groupId, targetIds: admins become members (owner only).
     */
    public static void revokeRights(WebConnection webConnection) {
        batch(webConnection, true, (group, self, targetId) -> GroupsDao.setRank(targetId, group.getId(), GroupMemberRank.MEMBER));
    }

    /**
     * POST groupId, targetIds: remove members (admins), admins can only be removed by the owner.
     */
    public static void remove(WebConnection webConnection) {
        batch(webConnection, false, (group, self, targetId) -> {
            GroupMember target = group.getMember(targetId);

            if (target == null || (target.getMemberRank() == GroupMemberRank.ADMINISTRATOR && self.getMemberRank() != GroupMemberRank.OWNER)) {
                return false;
            }

            if (!GroupsDao.removeMember(targetId, group.getId())) {
                return false;
            }

            GroupsDao.resetFavourite(targetId, group.getId());
            return true;
        });
    }

    /**
     * POST groupId, targetIds: accept membership requests (admins).
     */
    public static void accept(WebConnection webConnection) {
        batch(webConnection, false, (group, self, targetId) -> GroupsDao.acceptMember(targetId, group.getId()));
    }

    /**
     * POST groupId, targetIds: decline membership requests (admins).
     */
    public static void decline(WebConnection webConnection) {
        batch(webConnection, false, (group, self, targetId) -> {
            GroupMember target = GroupMemberDao.getMember(group.getId(), targetId);
            return target != null && target.isPending() && GroupsDao.removeMember(targetId, group.getId());
        });
    }

    private interface MemberAction {
        boolean apply(CmsGroup group, GroupMember self, int targetId);
    }

    /**
     * Run an action for every selected user except the owner and oneself, then refresh the changed users in game.
     */
    private static void batch(WebConnection webConnection, boolean ownerOnly, MemberAction action) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : GroupUtil.getGroup(webConnection);
        GroupMember self = group == null ? null : group.getMember(user.getId());

        if (!CmsGroup.isAdmin(self) || (ownerOnly && self.getMemberRank() != GroupMemberRank.OWNER)) {
            webConnection.send("");
            return;
        }

        for (int targetId : getTargets(webConnection)) {
            if (targetId != group.getOwnerId() && targetId != user.getId() && action.apply(group, self, targetId)) {
                GroupUtil.refreshPermissions(targetId);
            }
        }

        webConnection.send("OK");
    }

    /**
     * targetIds: repeated values or a comma separated list of user ids, at most 100.
     */
    private static Set<Integer> getTargets(WebConnection webConnection) {
        Set<Integer> targets = new LinkedHashSet<>();
        var values = webConnection.post().contains("targetIds") ? webConnection.post().getArray("targetIds") : java.util.List.<String>of();

        for (String value : values) {
            for (String id : value.split(",")) {
                if (targets.size() < MAX_TARGETS && id.trim().matches("\\d{1,9}")) {
                    targets.add(Integer.parseInt(id.trim()));
                }
            }
        }

        return targets;
    }

    // Favourite group

    public static void confirmSelectFavourite(WebConnection webConnection) {
        CmsGroup group = HomeUtil.getUser(webConnection) == null ? null : GroupUtil.getGroup(webConnection);

        if (group == null) {
            return;
        }

        var template = webConnection.template("groups/favourite/confirm_select_favourite");
        template.set("groupName", group.getName());
        template.render();
    }

    /**
     * POST groupId: make a group (owned or joined, not pending) the favourite: its badge is shown in rooms.
     */
    public static void selectFavourite(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : GroupUtil.getGroup(webConnection);

        if (group == null || !group.isMember(user.getId())) {
            webConnection.send("");
            return;
        }

        GroupsDao.setFavourite(user.getId(), group.getId());
        GroupUtil.refreshPermissions(user.getId());
        webConnection.send("OK");
    }

    public static void confirmDeselectFavourite(WebConnection webConnection) {
        if (HomeUtil.getUser(webConnection) != null) {
            webConnection.template("groups/favourite/confirm_deselect_favourite").render();
        }
    }

    /**
     * POST groupId: no favourite group any more (only if it was this group).
     */
    public static void deselectFavourite(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : GroupUtil.getGroup(webConnection);

        if (group == null) {
            webConnection.send("");
            return;
        }

        if (GroupsDao.resetFavourite(user.getId(), group.getId())) {
            GroupUtil.refreshPermissions(user.getId());
        }

        webConnection.send("OK");
    }
}
