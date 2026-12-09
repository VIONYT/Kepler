package org.alexdev.http.kepler.template.binders;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.duckhttpd.template.TemplateBinder;
import org.alexdev.http.kepler.util.SessionUtil;

/**
 * {{ session.loggedIn }} and {{ session.currentPage }} (session key "page", selects the navigation tab).
 */
public class SessionBinder implements TemplateBinder {
    private boolean loggedIn;
    private String currentPage;

    @Override
    public void onRegister(Template template, WebConnection webConnection) {
        if (webConnection != null) {
            this.currentPage = webConnection.session().getString("page");
            this.loggedIn = webConnection.session().getBoolean(SessionUtil.LOGGED_IN);
        }

        template.set("session", this);
    }

    public boolean isLoggedIn() {
        return loggedIn;
    }

    public String getCurrentPage() {
        return currentPage;
    }
}
