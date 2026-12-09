package org.alexdev.http.kepler.controllers.site;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.NewsDao;
import org.alexdev.http.kepler.util.SessionUtil;

public class HomepageController {
    /**
     * Frontpage with the login form, or /me when logged in.
     */
    public static void homepage(WebConnection webConnection) {
        if (webConnection.session().getBoolean(SessionUtil.LOGGED_IN)) {
            webConnection.redirect("/me");
            return;
        }

        var template = webConnection.template("index");
        template.set("username", webConnection.get().getString("username"));
        template.set("articles", NewsDao.getArticles(false, 0, 3));
        template.render();

        // Delete alert after it's been rendered
        if (webConnection.session().contains("alertMessage")) {
            webConnection.session().delete("alertMessage");
        }
    }

    public static void maintenance(WebConnection webConnection) {
        webConnection.template("maintenance").render();
    }
}
