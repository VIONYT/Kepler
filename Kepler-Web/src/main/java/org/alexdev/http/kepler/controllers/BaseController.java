package org.alexdev.http.kepler.controllers;

import io.netty.handler.codec.http.HttpResponseStatus;
import org.alexdev.duckhttpd.routes.Route;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.util.config.Settings;
import org.alexdev.http.kepler.Routes;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Runs before every request, also for static files.
 */
public class BaseController implements Route {
    private static final Pattern SESSION_ID = Pattern.compile("[0-9a-f]{64}");

    @Override
    public void handleRoute(WebConnection webConnection) {
        // duckHTTPD uses the session cookie as file name: only accept its own ids, never paths like ../x
        if (!SESSION_ID.matcher(webConnection.getSessionId().getFingerprint()).matches()) {
            webConnection.getSessionId().generateFingerprint();
            webConnection.session().getAttributes().clear();
        }

        SessionUtil.dropIfRevoked(webConnection);

        if (webConnection.isRequestHandled()) { // a route, not a static file: one DB read per page
            SessionUtil.dropIfPasswordChanged(webConnection);
        }

        SessionUtil.setSessionCookie(webConnection);

        // duckHTTPD serves static files from site.directory without checking for "..": refuse it here
        if (!isSafePath(webConnection.request().uri())) {
            webConnection.send(Settings.getInstance().getDefaultResponses().getResponse(HttpResponseStatus.NOT_FOUND, webConnection));
            return;
        }

        if (webConnection.isRequestHandled() && GameConfiguration.getInstance().getBoolean("maintenance")) {
            String route = webConnection.getRouteRequest();

            if (!route.startsWith("/maintenance") && !route.startsWith("/" + Routes.HOUSEKEEPING_PATH)) {
                webConnection.redirect("/maintenance");
            }
        }
    }

    private static boolean isSafePath(String uri) {
        try {
            return !URLDecoder.decode(uri.split("\\?", 2)[0], StandardCharsets.UTF_8).contains("..");
        } catch (IllegalArgumentException e) { // broken %-escape
            return false;
        }
    }
}
