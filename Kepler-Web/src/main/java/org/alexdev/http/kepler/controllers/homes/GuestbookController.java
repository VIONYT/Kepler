package org.alexdev.http.kepler.controllers.homes;

import org.alexdev.duckhttpd.response.ResponseBuilder;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.dao.GuestbookDao;
import org.alexdev.http.kepler.dao.HomesDao;
import org.alexdev.http.kepler.dao.WidgetDao;
import org.alexdev.http.kepler.game.homes.GuestbookEntry;
import org.alexdev.http.kepler.game.homes.Widget;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.game.player.PlayerDetails;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Guestbook widget: every logged in user may post on a public guestbook (owner and friends on a private one, members
 * on a private group guestbook), the owner (group owner/admins) and the author may delete an entry.
 */
public class GuestbookController {
    public static final int MAX_LENGTH = 200;

    /**
     * POST message: preview of an entry (escaped BBCode).
     */
    public static void preview(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        var template = webConnection.template("homes/widget/guestbook/preview");
        template.set("message", GuestbookEntry.format(getMessage(webConnection)));
        template.set("formattedDate", LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMM d, yyyy h:mm:ss a", Locale.ENGLISH)));
        template.render();
    }

    /**
     * POST widgetId, message: add an entry (max 200 characters, longer text is cut).
     */
    public static void add(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        Widget widget = getGuestbook(webConnection, user);
        String message = getMessage(webConnection);

        if (widget == null || message.isBlank() || !widget.isPostingAllowed(user.getId())) {
            webConnection.send("");
            return;
        }

        GuestbookEntry entry = GuestbookDao.getEntry(GuestbookDao.create(user.getId(), homeId(widget), widget.getGroupId(), message));

        if (entry == null) {
            webConnection.send("");
            return;
        }

        if (user.isWordFilterEnabled()) {
            entry.applyWordfilter();
        }

        var template = webConnection.template("homes/widget/guestbook/add");
        template.set("entry", entry);
        template.set("sticker", widget);
        template.set("hasDeletePermission", true);
        template.render();
    }

    /**
     * POST widgetId, entryId: delete an entry of this guestbook (home owner or author).
     */
    public static void remove(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        Widget widget = getGuestbook(webConnection, user);
        GuestbookEntry entry = GuestbookDao.getEntry(HomeUtil.intParam(webConnection, "entryId"));

        if (widget == null || entry == null || entry.getHomeId() != homeId(widget) || entry.getGroupId() != widget.getGroupId()
                || (!widget.isGuestbookAdmin(user.getId()) && user.getId() != entry.getUserId())) {
            webConnection.send("");
            return;
        }

        GuestbookDao.delete(entry.getId(), homeId(widget), widget.getGroupId());

        var template = webConnection.template("homes/widget/guestbook_widget");
        template.set("editMode", widget.getGroupId() > 0 ? GroupsDao.getEditGroup(user.getId()) == widget.getGroupId()
                : user.getId() == widget.getUserId() && HomesDao.hasEditSession(user.getId()));
        template.set("sticker", widget);
        template.render();
    }

    /**
     * POST widgetId: the owner switches the guestbook between public and friends only.
     */
    public static void configure(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        Widget widget = getGuestbook(webConnection, user);

        if (widget == null || !widget.isGuestbookAdmin(user.getId())) {
            webConnection.send("");
            return;
        }

        widget.setExtraData(widget.getGuestbookState().equals("private") ? "public" : "private");

        if (widget.getGroupId() > 0) {
            WidgetDao.saveGroupItem(widget);
        } else {
            WidgetDao.save(widget);
        }

        webConnection.send(ResponseBuilder.create("text/javascript", """
                var el = $("guestbook-type");
                if (el) {
                	if (el.hasClassName("public")) {
                		el.className = "private";
                		new Effect.Pulsate(el, { duration: 1.0, afterFinish : function() { Element.setOpacity(el, 1); } });
                	} else {
                		new Effect.Pulsate(el, { duration: 1.0, afterFinish : function() { Element.setOpacity(el, 0); el.className = "public"; } });
                	}
                }"""));
    }

    private static Widget getGuestbook(WebConnection webConnection, PlayerDetails user) {
        int widgetId = HomeUtil.intParam(webConnection, "widgetId");
        Widget widget = WidgetDao.getWidget(widgetId);

        if (widget == null) {
            widget = WidgetDao.getGroupWidget(widgetId);
        }

        return widget != null && widget.isWidget("guestbookwidget") && HomeUtil.isVisible(widget, user) ? widget : null;
    }

    // Group guestbooks have home_id 0
    private static int homeId(Widget widget) {
        return widget.getGroupId() > 0 ? 0 : widget.getUserId();
    }

    private static String getMessage(WebConnection webConnection) {
        String message = SessionUtil.getRawPost(webConnection, "message").trim();
        return message.length() > MAX_LENGTH ? message.substring(0, MAX_LENGTH) : message;
    }
}
