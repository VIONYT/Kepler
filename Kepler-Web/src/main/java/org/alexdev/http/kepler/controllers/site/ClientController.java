package org.alexdev.http.kepler.controllers.site;

import org.alexdev.duckhttpd.response.ResponseBuilder;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.SiteDao;
import org.alexdev.http.kepler.server.Watchdog;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.game.player.PlayerDetails;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;

public class ClientController {
    /**
     * The v14 Shockwave client page. Every visit writes a new random SSO ticket to users.sso_ticket, the game
     * server logs in with it once (reset.sso.after.login).
     */
    public static void client(WebConnection webConnection) {
        var template = webConnection.template("client");
        PlayerDetails playerDetails = SessionUtil.getUser(webConnection, template);

        if (playerDetails == null) {
            return;
        }

        String ssoTicket = UUID.randomUUID().toString();
        SiteDao.setSsoTicket(playerDetails.getId(), ssoTicket);

        template.set("ssoTicket", ssoTicket);
        template.render();
    }

    /**
     * Users online counter of the client page (web-gallery JavaScript polls it).
     */
    public static void updateHabboCount(WebConnection webConnection) {
        var response = ResponseBuilder.create("");
        response.headers().set("X-JSON", "{\"habboCountText\":\"" + NumberFormat.getNumberInstance(Locale.US).format(Watchdog.USERS_ONLINE) + " members online\"}");
        webConnection.send(response);
    }

    public static void blank(WebConnection webConnection) {
        webConnection.send("");
    }
}
