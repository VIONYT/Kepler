package org.alexdev.http.kepler;

import org.alexdev.duckhttpd.routes.RouteManager;
import org.alexdev.http.kepler.controllers.BaseController;
import org.alexdev.http.kepler.controllers.site.AccountController;
import org.alexdev.http.kepler.controllers.site.ClientController;
import org.alexdev.http.kepler.controllers.site.HomepageController;
import org.alexdev.http.kepler.controllers.site.NewsController;
import org.alexdev.http.kepler.controllers.site.RegisterController;

public class Routes {
    public static final String HOUSEKEEPING_PATH = "allseeingeye/hk";

    public static void register() {
        // Runs before every request (also static files)
        RouteManager.addRoute("", new BaseController());

        RouteManager.addRoute(new String[] { "/", "/index", "/home" }, HomepageController::homepage);
        RouteManager.addRoute("/maintenance", HomepageController::maintenance);

        // Account
        RouteManager.addRoute("/account/submit", AccountController::submit);
        RouteManager.addRoute("/account/logout", AccountController::logout);
        RouteManager.addRoute("/me", AccountController::me);

        // Register
        RouteManager.addRoute("/register", RegisterController::register);
        RouteManager.addRoute("/captcha.jpg", RegisterController::captcha);
        RouteManager.addRoute("/habblet/ajax/namecheck", RegisterController::nameCheck);

        // News: /articles, /articles/{id}-{slug}, /articles/archive, /articles/category/{index} (NewsController parses the path)
        RouteManager.addRoute(new String[] { "/articles", "/articles/*" }, NewsController::articles);

        // Client
        RouteManager.addRoute("/client", ClientController::client);
        RouteManager.addRoute("/components/updateHabboCount", ClientController::updateHabboCount);
        RouteManager.addRoute("/clientlog/update", ClientController::blank);
        RouteManager.addRoute("/cacheCheck", ClientController::blank);
    }
}
