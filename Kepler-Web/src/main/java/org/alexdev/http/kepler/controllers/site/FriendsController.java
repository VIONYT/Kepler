package org.alexdev.http.kepler.controllers.site;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.AccountDao;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.http.kepler.util.RconUtil;
import org.alexdev.kepler.dao.mysql.MessengerDao;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.messenger.Messenger;
import org.alexdev.kepler.game.messenger.MessengerUser;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.server.rcon.messages.RconHeader;

import java.util.Map;

/**
 * Header quickmenu (friends, groups, rooms) and the "Search Habbos" habblet on /me with friend requests.
 * Not ported: the email invitation and referral link (no referral reward on v14, see the Empfehlungen notes).
 */
public class FriendsController {
    private static final int SEARCH_PAGE_SIZE = 5;
    private static final Object REQUEST_LOCK = new Object();

    /**
     * /quickmenu/friends_all: online and offline friends (10 each, by last login).
     */
    public static void quickmenuFriends(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        var friends = AccountDao.getFriends(user.getId(), "", 1000, 0);
        var template = webConnection.template("quickmenu/friends_all");
        template.set("onlineFriends", friends.stream().filter(f -> isTrue(f.get("online"))).limit(10).toList());
        template.set("offlineFriends", friends.stream().filter(f -> !isTrue(f.get("online"))).limit(10).toList());
        template.render();
    }

    /**
     * /quickmenu/groups: the user's groups.
     */
    public static void quickmenuGroups(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        var template = webConnection.template("quickmenu/groups");
        template.set("groups", GroupsDao.getJoinedGroups(user.getId()));
        template.render();
    }

    /**
     * /quickmenu/rooms: the user's own rooms.
     */
    public static void quickmenuRooms(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        var template = webConnection.template("quickmenu/rooms");
        template.set("rooms", AccountDao.getOwnRooms(user.getId()));
        template.render();
    }

    /**
     * POST /habblet/habbosearchcontent (searchString, pageNumber): users whose name starts with the text.
     */
    public static void search(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        String search = HomeUtil.param(webConnection, "searchString").trim();
        int page = Math.min(Math.max(1, HomeUtil.intParam(webConnection, "pageNumber")), 1000);
        var template = webConnection.template("habblet/invite_searchContent");

        if (search.length() < 2 || search.length() > 30) {
            template.set("searchResults", java.util.List.of());
            template.render();
            return;
        }

        var results = AccountDao.searchUsers(search, user.getId(), SEARCH_PAGE_SIZE + 1, (page - 1) * SEARCH_PAGE_SIZE);

        template.set("searchResults", results.subList(0, Math.min(results.size(), SEARCH_PAGE_SIZE)));
        template.set("currentPage", page);
        template.set("totalPages", results.size() > SEARCH_PAGE_SIZE ? page + 1 : page);
        template.set("previousPageId", page > 1 ? page - 1 : -1);
        template.set("nextPageId", results.size() > SEARCH_PAGE_SIZE ? page + 1 : -1);
        template.set("friendIds", MessengerDao.getFriends(user.getId()).keySet());
        template.render();
    }

    /**
     * POST /habblet/ajax/confirmAddFriend (accountId): confirmation dialog.
     */
    public static void confirmAddFriend(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        PlayerDetails target = PlayerDao.getDetails(HomeUtil.intParam(webConnection, "accountId"));

        if (target == null) {
            webConnection.send("");
            return;
        }

        var template = webConnection.template("habblet/invite_confirmAddFriend");
        template.set("username", target.getName());
        template.render();
    }

    /**
     * POST /habblet/ajax/addFriend (accountId): friend request with the hotel's rules (MESSENGER_REQUESTBUDDY);
     * RCON friend_request shows it in the console of an online user.
     */
    public static void addFriend(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        var template = webConnection.template("habblet/invite_addFriend");
        template.set("message", requestFriend(user, HomeUtil.intParam(webConnection, "accountId")));
        template.render();
    }

    private static String requestFriend(PlayerDetails user, int targetId) {
        PlayerDetails target = targetId == user.getId() ? null : PlayerDao.getDetails(targetId);

        if (target == null) {
            return "There was an error finding the user for the friend request.";
        }

        synchronized (REQUEST_LOCK) {
            Messenger callee = new Messenger(user);
            Messenger messenger = new Messenger(target);

            if (callee.isFriendsLimitReached()) {
                return "Your friends list is full.";
            } else if (messenger.hasFriend(user.getId())) {
                return "This person is already your friend.";
            } else if (messenger.hasRequest(user.getId())) {
                return "There is already a friend request for this user.";
            } else if (messenger.isFriendsLimitReached()) {
                return "This user's friend list is full.";
            } else if (!messenger.isAllowsFriendRequests()) {
                return "This user does not accept friend requests at the moment.";
            }

            MessengerDao.newRequest(new MessengerUser(user), new MessengerUser(target));
        }

        RconUtil.sendCommand(RconHeader.FRIEND_REQUEST, Map.of("userId", user.getId(), "friendId", target.getId()));
        return "Friend request has been sent successfully.";
    }

    private static boolean isTrue(Object tinyint) {
        return Boolean.TRUE.equals(tinyint) || (tinyint instanceof Number n && n.intValue() != 0);
    }
}
