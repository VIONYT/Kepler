package org.alexdev.http.kepler.controllers.homes;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.HomesDao;
import org.alexdev.http.kepler.dao.WidgetDao;
import org.alexdev.http.kepler.game.homes.HomeProfile;
import org.alexdev.http.kepler.game.homes.Widget;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.PlayerDetails;

/**
 * Paging and actions of the badges, friends and rating widgets on a home (also for guests where read-only).
 */
public class WidgetHabbletController {
    /**
     * widgetId, pageNumber: a page of the badges widget.
     */
    public static void badgePaging(WebConnection webConnection) {
        PlayerDetails viewer = HomeUtil.getViewer(webConnection);
        Widget widget = getWidget(webConnection, viewer, "widgetId", "badgeswidget");

        if (widget == null) {
            return;
        }

        int pages = widget.getBadgePages();
        int page = Math.max(1, Math.min(pages, HomeUtil.intParam(webConnection, "pageNumber")));

        var template = webConnection.template("homes/widget/habblet/badgepaging");
        template.set("sticker", widget);
        template.set("pages", pages);
        template.set("currentPage", page);
        template.render();
    }

    /**
     * widgetId, pageNumber, searchString: a page of the friends widget.
     */
    public static void friendPaging(WebConnection webConnection) {
        PlayerDetails viewer = HomeUtil.getViewer(webConnection);
        Widget widget = getWidget(webConnection, viewer, "widgetId", "friendswidget");

        if (widget == null) {
            return;
        }

        String search = HomeUtil.param(webConnection, "searchString");
        int pages = widget.getFriendsPages(search);

        var template = webConnection.template("homes/widget/habblet/friendsearchpaging");
        template.set("sticker", widget);
        template.set("search", search);
        template.set("currentPage", Math.max(1, Math.min(pages, HomeUtil.intParam(webConnection, "pageNumber"))));
        template.render();
    }

    /**
     * anAccountId: info box of a user in the friends widget (hidden homes are not shown, HomeUtil.isHomeVisible).
     */
    public static void avatarInfo(WebConnection webConnection) {
        PlayerDetails viewer = HomeUtil.getViewer(webConnection);
        PlayerDetails avatar = PlayerDao.getDetails(HomeUtil.intParam(webConnection, "anAccountId"));
        HomeProfile profile = avatar == null ? null : HomesDao.getProfile(avatar.getId());

        if (!HomeUtil.isHomeVisible(avatar, profile, viewer)) {
            webConnection.send("");
            return;
        }

        var template = webConnection.template("homes/widget/habblet/avatarinfo");
        template.set("avatar", avatar);
        template.set("avatarProfile", profile);
        template.render();
    }

    /**
     * POST ratingId, givenRate (1-5): rate a home once, not the own one.
     */
    public static void rate(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        Widget widget = getWidget(webConnection, user, "ratingId", "ratingwidget");
        int rating = HomeUtil.intParam(webConnection, "givenRate");

        if (widget == null) {
            return;
        }

        if (rating < 1 || rating > 5 || widget.getUserId() == user.getId() || !HomesDao.rate(user.getId(), widget.getUserId(), rating)) {
            webConnection.send("");
            return;
        }

        renderRating(webConnection, widget);
    }

    /**
     * POST ratingId: the owner deletes all ratings of the home.
     */
    public static void resetRatings(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        Widget widget = getWidget(webConnection, user, "ratingId", "ratingwidget");

        if (widget == null) {
            return;
        }

        if (widget.getUserId() != user.getId()) {
            webConnection.send("");
            return;
        }

        HomesDao.resetRatings(user.getId());
        renderRating(webConnection, widget);
    }

    private static void renderRating(WebConnection webConnection, Widget widget) {
        var template = webConnection.template("homes/widget/habblet/rate");
        template.set("sticker", WidgetDao.getWidget(widget.getId()));
        template.render();
    }

    /**
     * A placed, visible widget of the given kind, or null (an empty response was sent).
     */
    private static Widget getWidget(WebConnection webConnection, PlayerDetails viewer, String param, String data) {
        Widget widget = WidgetDao.getWidget(HomeUtil.intParam(webConnection, param));

        if (widget == null || !widget.isWidget(data) || !HomeUtil.isVisible(widget, viewer)) {
            webConnection.send("");
            return null;
        }

        return widget;
    }
}
