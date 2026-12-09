package org.alexdev.http.kepler;

import org.alexdev.duckhttpd.routes.RouteManager;
import org.alexdev.http.kepler.controllers.BaseController;
import org.alexdev.http.kepler.controllers.homes.GuestbookController;
import org.alexdev.http.kepler.controllers.homes.HomesController;
import org.alexdev.http.kepler.controllers.homes.StoreController;
import org.alexdev.http.kepler.controllers.homes.WidgetController;
import org.alexdev.http.kepler.controllers.homes.WidgetHabbletController;
import org.alexdev.http.kepler.controllers.site.AccountController;
import org.alexdev.http.kepler.controllers.site.ClientController;
import org.alexdev.http.kepler.controllers.site.HomepageController;
import org.alexdev.http.kepler.controllers.site.MinimailController;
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

        // Minimail (habblet on /me, minimail.js)
        RouteManager.addRoute("/minimail/loadMessages", MinimailController::loadMessages);
        RouteManager.addRoute("/minimail/recipients", MinimailController::recipients);
        RouteManager.addRoute("/minimail/preview", MinimailController::preview);
        RouteManager.addRoute("/minimail/sendMessage", MinimailController::sendMessage);
        RouteManager.addRoute("/minimail/loadMessage", MinimailController::loadMessage);
        RouteManager.addRoute("/minimail/deleteMessage", MinimailController::deleteMessage);
        RouteManager.addRoute("/minimail/undeleteMessage", MinimailController::undeleteMessage);
        RouteManager.addRoute("/minimail/emptyTrash", MinimailController::emptyTrash);

        // Homes (/home/{name}, /home/{id}/id) and their edit mode
        RouteManager.addRoute(new String[] { "/home/*", "/home/*/id" }, HomesController::home);
        RouteManager.addRoute("/myhabbo/startSession/*", HomesController::startEditing);
        RouteManager.addRoute("/myhabbo/cancel/*", HomesController::cancelEditing);
        RouteManager.addRoute("/myhabbo/save", HomesController::save);
        RouteManager.addRoute("/myhabbo/store/inventory", HomesController::inventory);
        RouteManager.addRoute("/myhabbo/store/inventory_items", HomesController::inventoryItems);
        RouteManager.addRoute("/myhabbo/store/inventory_preview", HomesController::inventoryPreview);
        RouteManager.addRoute("/myhabbo/sticker/place_sticker", WidgetController::placeSticker);
        RouteManager.addRoute("/myhabbo/sticker/remove_sticker", WidgetController::removeSticker);
        RouteManager.addRoute("/myhabbo/widget/add", WidgetController::placeWidget);
        RouteManager.addRoute("/myhabbo/widget/delete", WidgetController::removeWidget);
        RouteManager.addRoute("/myhabbo/widget/edit", WidgetController::editWidget);
        RouteManager.addRoute("/myhabbo/stickie/edit", WidgetController::editNote);
        RouteManager.addRoute("/myhabbo/stickie/delete", WidgetController::deleteNote);
        RouteManager.addRoute("/myhabbo/noteeditor/editor", WidgetController::noteEditor);
        RouteManager.addRoute("/myhabbo/noteeditor/preview", WidgetController::notePreview);
        RouteManager.addRoute("/myhabbo/noteeditor/place", WidgetController::placeNote);
        RouteManager.addRoute("/myhabbo/linktool/search", WidgetController::linkSearch);

        // Web store (stickers, backgrounds, notes for credits)
        RouteManager.addRoute("/myhabbo/store/main", StoreController::main);
        RouteManager.addRoute("/myhabbo/store/items", StoreController::items);
        RouteManager.addRoute("/myhabbo/store/preview", StoreController::preview);
        RouteManager.addRoute("/myhabbo/store/purchase_confirm", StoreController::purchaseConfirm);
        RouteManager.addRoute("/myhabbo/store/background_warning", StoreController::backgroundWarning);
        RouteManager.addRoute("/myhabbo/store/purchase_stickers", StoreController::purchaseStickers);
        RouteManager.addRoute("/myhabbo/store/purchase_backgrounds", StoreController::purchaseBackgrounds);
        RouteManager.addRoute("/myhabbo/store/purchase_stickie_notes", StoreController::purchaseNotes);

        // Home widgets
        RouteManager.addRoute("/myhabbo/guestbook/preview", GuestbookController::preview);
        RouteManager.addRoute("/myhabbo/guestbook/add", GuestbookController::add);
        RouteManager.addRoute("/myhabbo/guestbook/remove", GuestbookController::remove);
        RouteManager.addRoute("/myhabbo/guestbook/configure", GuestbookController::configure);
        RouteManager.addRoute("/myhabbo/badgelist/badgepaging", WidgetHabbletController::badgePaging);
        RouteManager.addRoute("/myhabbo/avatarlist/friendsearchpaging", WidgetHabbletController::friendPaging);
        RouteManager.addRoute("/myhabbo/avatarlist/avatarinfo", WidgetHabbletController::avatarInfo);
        RouteManager.addRoute("/myhabbo/rating/rate", WidgetHabbletController::rate);
        RouteManager.addRoute("/myhabbo/rating/reset_ratings", WidgetHabbletController::resetRatings);

        // Client
        RouteManager.addRoute("/client", ClientController::client);
        RouteManager.addRoute("/components/updateHabboCount", ClientController::updateHabboCount);
        RouteManager.addRoute("/clientlog/update", ClientController::blank);
        RouteManager.addRoute("/cacheCheck", ClientController::blank);
    }
}
