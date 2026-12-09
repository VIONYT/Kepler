package org.alexdev.http.kepler;

import org.alexdev.duckhttpd.routes.RouteManager;
import org.alexdev.http.kepler.controllers.BaseController;
import org.alexdev.http.kepler.controllers.housekeeping.*;
import org.alexdev.http.kepler.controllers.groups.DiscussionController;
import org.alexdev.http.kepler.controllers.groups.GroupController;
import org.alexdev.http.kepler.controllers.groups.GroupEditController;
import org.alexdev.http.kepler.controllers.groups.GroupHabbletController;
import org.alexdev.http.kepler.controllers.groups.GroupMemberController;
import org.alexdev.http.kepler.controllers.homes.GuestbookController;
import org.alexdev.http.kepler.controllers.homes.HomesController;
import org.alexdev.http.kepler.controllers.homes.StoreController;
import org.alexdev.http.kepler.controllers.homes.WidgetController;
import org.alexdev.http.kepler.controllers.homes.WidgetHabbletController;
import org.alexdev.http.kepler.controllers.site.AccountController;
import org.alexdev.http.kepler.controllers.site.ClientController;
import org.alexdev.http.kepler.controllers.site.CommunityController;
import org.alexdev.http.kepler.controllers.site.CreditsController;
import org.alexdev.http.kepler.controllers.site.FriendsController;
import org.alexdev.http.kepler.controllers.site.HomepageController;
import org.alexdev.http.kepler.controllers.site.MinimailController;
import org.alexdev.http.kepler.controllers.site.NewsController;
import org.alexdev.http.kepler.controllers.site.PagesController;
import org.alexdev.http.kepler.controllers.site.ProfileController;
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

        // Account settings (/profile?tab=...), motto habblet on /me, friend management
        RouteManager.addRoute("/profile", ProfileController::profile);
        RouteManager.addRoute("/profile/profileupdate", ProfileController::profileUpdate);
        RouteManager.addRoute("/profile/emailupdate", ProfileController::emailUpdate);
        RouteManager.addRoute("/profile/passwordupdate", ProfileController::passwordUpdate);
        RouteManager.addRoute("/profile/securitysettingupdate", ProfileController::tradeUpdate);
        RouteManager.addRoute("/habblet/ajax/updatemotto", ProfileController::updateMotto);
        RouteManager.addRoute("/friendmanagement/ajax/viewcategory", ProfileController::viewFriends);
        RouteManager.addRoute("/friendmanagement/ajax/deletefriends", ProfileController::deleteFriends);

        // Header quickmenu and the "Search Habbos" habblet (friend requests)
        RouteManager.addRoute("/quickmenu/friends_all", FriendsController::quickmenuFriends);
        RouteManager.addRoute("/quickmenu/groups", FriendsController::quickmenuGroups);
        RouteManager.addRoute("/quickmenu/rooms", FriendsController::quickmenuRooms);
        RouteManager.addRoute("/habblet/habbosearchcontent", FriendsController::search);
        RouteManager.addRoute("/habblet/ajax/confirmAddFriend", FriendsController::confirmAddFriend);
        RouteManager.addRoute("/habblet/ajax/addFriend", FriendsController::addFriend);

        // Credits: purse + vouchers, history, Habbo Club, collectables
        RouteManager.addRoute("/credits", CreditsController::credits);
        RouteManager.addRoute("/habblet/ajax/redeemvoucher", CreditsController::redeemVoucher);
        RouteManager.addRoute("/credits/history", CreditsController::history);
        RouteManager.addRoute(new String[] { "/club", "/credits/club" }, CreditsController::club);
        RouteManager.addRoute("/habboclub/habboclub_confirm", CreditsController::clubConfirm);
        RouteManager.addRoute("/habboclub/habboclub_subscribe", CreditsController::clubSubscribe);
        RouteManager.addRoute("/habblet/ajax/habboclub_enddate", CreditsController::clubEndDate);
        RouteManager.addRoute("/credits/collectables", CreditsController::collectables);

        // Games, FAQ, tags
        RouteManager.addRoute("/games", PagesController::games);
        RouteManager.addRoute("/habblet/personalhighscores", PagesController::highscores);
        RouteManager.addRoute(new String[] { "/help", "/help/*" }, PagesController::faq);
        RouteManager.addRoute(new String[] { "/tag", "/tag/*" }, PagesController::tag);
        RouteManager.addRoute("/habblet/ajax/tagfight", PagesController::tagFight);

        // Register
        RouteManager.addRoute("/register", RegisterController::register);
        RouteManager.addRoute("/captcha.jpg", RegisterController::captcha);
        RouteManager.addRoute("/habblet/ajax/namecheck", RegisterController::nameCheck);

        // News: /articles, /articles/{id}-{slug}, /articles/archive, /articles/category/{index} (NewsController parses the path)
        RouteManager.addRoute(new String[] { "/articles", "/articles/*" }, NewsController::articles);

        // Community page and its ajax tabs (top rated rooms, hot groups)
        RouteManager.addRoute("/community", CommunityController::community);
        RouteManager.addRoute("/habblet/proxy", CommunityController::habbletProxy);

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

        // Groups: /groups/{alias} or /groups/{id}/id, with /discussions[/page/{n}] and /discussions/{topic}/id[/page/{n}]
        // (GroupController parses the path; the exact /groups/actions/... routes are matched first)
        RouteManager.addRoute("/groups/*", GroupController::route);
        RouteManager.addRoute("/groups/actions/startEditingSession/*", GroupController::startEditing);
        RouteManager.addRoute("/groups/actions/cancelEditingSession", GroupController::cancelEditing);
        RouteManager.addRoute("/groups/actions/saveEditingSession", GroupEditController::save);
        RouteManager.addRoute("/myhabbo/avatarlist/membersearchpaging", GroupController::memberPaging);
        RouteManager.addRoute("/myhabbo/groups/groupinfo", GroupController::groupInfo);
        RouteManager.addRoute("/grouppurchase/group_create_form", GroupHabbletController::createForm);
        RouteManager.addRoute("/grouppurchase/purchase_confirmation", GroupHabbletController::purchaseConfirmation);
        RouteManager.addRoute("/grouppurchase/purchase_ajax", GroupHabbletController::purchase);
        RouteManager.addRoute("/groups/actions/group_settings", GroupHabbletController::settings);
        RouteManager.addRoute("/groups/actions/update_group_settings", GroupHabbletController::updateSettings);
        RouteManager.addRoute("/groups/actions/check_group_url", GroupHabbletController::checkUrl);
        RouteManager.addRoute("/groups/actions/show_badge_editor", GroupHabbletController::showBadgeEditor);
        RouteManager.addRoute("/groups/actions/update_group_badge", GroupHabbletController::updateBadge);
        RouteManager.addRoute("/groups/actions/confirm_delete_group", GroupHabbletController::confirmDelete);
        RouteManager.addRoute("/groups/actions/delete_group", GroupHabbletController::delete);
        RouteManager.addRoute("/groups/actions/join", GroupMemberController::join);
        RouteManager.addRoute("/groups/actions/confirm_leave", GroupMemberController::confirmLeave);
        RouteManager.addRoute("/groups/actions/leave", GroupMemberController::leave);
        RouteManager.addRoute("/groups/actions/confirm_select_favorite", GroupMemberController::confirmSelectFavourite);
        RouteManager.addRoute("/groups/actions/select_favorite", GroupMemberController::selectFavourite);
        RouteManager.addRoute("/groups/actions/confirm_deselect_favorite", GroupMemberController::confirmDeselectFavourite);
        RouteManager.addRoute("/groups/actions/deselect_favorite", GroupMemberController::deselectFavourite);
        RouteManager.addRoute("/myhabbo/groups/memberlist", GroupMemberController::memberlist);
        RouteManager.addRoute("/myhabbo/groups/batch/confirm_give_rights", GroupMemberController::confirmGiveRights);
        RouteManager.addRoute("/myhabbo/groups/batch/give_rights", GroupMemberController::giveRights);
        RouteManager.addRoute("/myhabbo/groups/batch/confirm_revoke_rights", GroupMemberController::confirmRevokeRights);
        RouteManager.addRoute("/myhabbo/groups/batch/revoke_rights", GroupMemberController::revokeRights);
        RouteManager.addRoute("/myhabbo/groups/batch/confirm_remove", GroupMemberController::confirmRemove);
        RouteManager.addRoute("/myhabbo/groups/batch/remove", GroupMemberController::remove);
        RouteManager.addRoute("/myhabbo/groups/batch/confirm_accept", GroupMemberController::confirmAccept);
        RouteManager.addRoute("/myhabbo/groups/batch/accept", GroupMemberController::accept);
        RouteManager.addRoute("/myhabbo/groups/batch/confirm_decline", GroupMemberController::confirmDecline);
        RouteManager.addRoute("/myhabbo/groups/batch/decline", GroupMemberController::decline);

        // Group discussion forums
        RouteManager.addRoute("/discussions/actions/pingsession", DiscussionController::pingSession);
        RouteManager.addRoute("/discussions/actions/newtopic", DiscussionController::newTopic);
        RouteManager.addRoute("/discussions/actions/savetopic", DiscussionController::saveTopic);
        RouteManager.addRoute("/discussions/actions/previewtopic", DiscussionController::previewTopic);
        RouteManager.addRoute("/discussions/actions/previewpost", DiscussionController::previewPost);
        RouteManager.addRoute("/discussions/actions/opentopicsettings", DiscussionController::openTopicSettings);
        RouteManager.addRoute("/discussions/actions/confirm_delete_topic", DiscussionController::confirmDeleteTopic);
        RouteManager.addRoute("/discussions/actions/deletetopic", DiscussionController::deleteTopic);
        RouteManager.addRoute("/discussions/actions/savetopicsettings", DiscussionController::saveTopicSettings);
        RouteManager.addRoute("/discussions/actions/updatepost", DiscussionController::updatePost);
        RouteManager.addRoute("/discussions/actions/deletepost", DiscussionController::deletePost);
        RouteManager.addRoute("/discussions/actions/savepost", DiscussionController::savePost);

        // Housekeeping (staff pages); every handler checks login, rank, permission and the CSRF token itself
        String hk = "/" + HOUSEKEEPING_PATH;
        RouteManager.addRoute(new String[] { hk, hk + "/" }, HousekeepingController::dashboard);
        RouteManager.addRoute(hk + "/login", HousekeepingController::login);
        RouteManager.addRoute(hk + "/logout", HousekeepingController::logout);
        RouteManager.addRoute(hk + "/articles", HousekeepingNewsController::articles);
        RouteManager.addRoute(hk + "/articles/create", HousekeepingNewsController::create);
        RouteManager.addRoute(hk + "/articles/edit", HousekeepingNewsController::edit);
        RouteManager.addRoute(hk + "/articles/delete", HousekeepingNewsController::delete);
        RouteManager.addRoute(hk + "/articles/preview", HousekeepingNewsController::preview);
        RouteManager.addRoute(hk + "/users/search", HousekeepingUsersController::search);
        RouteManager.addRoute(hk + "/users/edit", HousekeepingUsersController::edit);
        RouteManager.addRoute(hk + "/bans", HousekeepingBansController::bans);
        RouteManager.addRoute(hk + "/bans/ban", HousekeepingBansController::ban);
        RouteManager.addRoute(hk + "/bans/unban", HousekeepingBansController::unban);
        RouteManager.addRoute(hk + "/room_ads", HousekeepingAdsController::roomAds);
        RouteManager.addRoute(hk + "/room_ads/create", HousekeepingAdsController::create);
        RouteManager.addRoute(hk + "/room_ads/save", HousekeepingAdsController::save);
        RouteManager.addRoute(hk + "/room_ads/delete", HousekeepingAdsController::delete);
        RouteManager.addRoute(hk + "/room_badges", HousekeepingRoomBadgesController::badges);
        RouteManager.addRoute(hk + "/room_badges/create", HousekeepingRoomBadgesController::create);
        RouteManager.addRoute(hk + "/room_badges/delete", HousekeepingRoomBadgesController::delete);
        RouteManager.addRoute(hk + "/transaction/lookup", HousekeepingTransactionsController::search);
        RouteManager.addRoute(hk + "/transaction/track_item", HousekeepingTransactionsController::trackItem);
        RouteManager.addRoute(hk + "/configurations", HousekeepingConfigController::configurations);

        // Client
        RouteManager.addRoute("/client", ClientController::client);
        RouteManager.addRoute("/components/updateHabboCount", ClientController::updateHabboCount);
        RouteManager.addRoute("/clientlog/update", ClientController::blank);
        RouteManager.addRoute("/cacheCheck", ClientController::blank);
    }
}
