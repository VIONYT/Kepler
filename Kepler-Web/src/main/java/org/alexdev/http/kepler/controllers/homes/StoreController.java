package org.alexdev.http.kepler.controllers.homes;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.AccountDao;
import org.alexdev.http.kepler.dao.StoreDao;
import org.alexdev.http.kepler.game.stickers.StickerCategory;
import org.alexdev.http.kepler.game.stickers.StickerManager;
import org.alexdev.http.kepler.game.stickers.StickerProduct;
import org.alexdev.http.kepler.game.stickers.StickerType;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.http.kepler.util.RconUtil;
import org.alexdev.kepler.dao.mysql.TransactionDao;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.server.rcon.messages.RconHeader;

import java.util.List;
import java.util.Map;

/**
 * Web store of the home editor: stickers, backgrounds and notes bought with credits.
 */
public class StoreController {
    /**
     * The store dialog with the first sticker category.
     */
    public static void main(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        int rank = user.getRank().getRankId();
        var stickerCategories = StickerManager.getCategories(rank, StickerCategory.STICKER_CATEGORY_TYPE);
        var backgroundCategories = StickerManager.getCategories(rank, StickerCategory.BACKGROUND_CATEGORY_TYPE);
        var first = !stickerCategories.isEmpty() ? stickerCategories.get(0) : backgroundCategories.isEmpty() ? null : backgroundCategories.get(0);
        List<StickerProduct> products = first == null ? List.of() : StickerManager.getProducts(first.getId());
        StickerProduct product = products.isEmpty() ? null : products.get(0);

        webConnection.headers().put("X-JSON", "[[\"Inventory\",\"Web Store\"],[" + (product == null ? "{\"itemCount\":0,\"titleKey\":\"\"}"
                : "{\"itemCount\":" + product.getAmount() + ",\"previewCssClass\":" + HtmlUtil.jsonString(product.getCssClass()) + ",\"titleKey\":\"\"}") + "]]");

        var template = webConnection.template("homes/store/main");
        template.set("stickerCategories", stickerCategories);
        template.set("backgroundCategories", backgroundCategories);
        template.set("products", products);
        template.set("product", product);
        template.set("emptyBoxes", HomesController.emptyBoxes(products.size(), 5));
        template.render();
    }

    /**
     * subCategoryId: the products of a category the user may see.
     */
    public static void items(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        StickerCategory category = StickerManager.getCategory(HomeUtil.intParam(webConnection, "subCategoryId"), user.getRank().getRankId());
        List<StickerProduct> products = category == null ? List.of() : StickerManager.getProducts(category.getId());

        var template = webConnection.template("homes/store/items");
        template.set("products", products);
        template.set("emptyBoxes", HomesController.emptyBoxes(products.size(), 5));
        template.render();
    }

    /**
     * productId: preview with price and the user's credits.
     */
    public static void preview(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        StickerProduct product = StickerManager.getBuyableProduct(HomeUtil.intParam(webConnection, "productId"), user.getRank().getRankId());

        if (product == null) {
            webConnection.send("");
            return;
        }

        String json = "\"itemCount\":" + product.getAmount() + ",\"previewCssClass\":" + HtmlUtil.jsonString(product.getCssClass())
                + ",\"titleKey\":" + HtmlUtil.jsonString(product.getName());

        if (product.getType() == StickerType.BACKGROUND) {
            json = "\"bgCssClass\":" + HtmlUtil.jsonString("b_" + product.getData()) + "," + json;
        }

        webConnection.headers().put("X-JSON", "[{" + json + "}]");

        var template = webConnection.template("homes/store/preview");
        template.set("product", product);
        template.render();
    }

    /**
     * productId: the purchase confirmation (or why it cannot be bought: not enough credits, in the hotel, free product
     * already owned; StoreDao.purchase enforces the same rules).
     */
    public static void purchaseConfirm(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getUser(webConnection);

        if (user == null) {
            return;
        }

        StickerProduct product = StickerManager.getBuyableProduct(HomeUtil.intParam(webConnection, "productId"), user.getRank().getRankId());

        if (product == null) {
            webConnection.send("");
            return;
        }

        var template = webConnection.template("homes/store/purchase_confirm");
        template.set("product", product);
        template.set("noCredits", user.getCredits() < product.getPrice());
        template.set("inHotel", product.getPrice() > 0 && AccountDao.isInHotel(user.getId()));
        template.set("owned", product.getPrice() == 0 && StoreDao.owns(user.getId(), product.getId()));
        template.render();
    }

    public static void backgroundWarning(WebConnection webConnection) {
        if (HomeUtil.getUser(webConnection) != null) {
            webConnection.template("homes/store/background_warning").render();
        }
    }

    public static void purchaseStickers(WebConnection webConnection) {
        purchase(webConnection, StickerType.STICKER);
    }

    public static void purchaseBackgrounds(WebConnection webConnection) {
        purchase(webConnection, StickerType.BACKGROUND);
    }

    public static void purchaseNotes(WebConnection webConnection) {
        purchase(webConnection, StickerType.NOTE);
    }

    /**
     * POST selectedId: buy a product. The credits are taken in the database (StoreDao.purchase: not while in the hotel,
     * free products once), logged in users_transactions and the game server reloads the balance (RCON refresh_credits,
     * in case the user logged in meanwhile).
     */
    private static void purchase(WebConnection webConnection, StickerType type) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        StickerProduct product = StickerManager.getBuyableProduct(HomeUtil.intParam(webConnection, "selectedId"), user.getRank().getRankId());

        if (product == null || product.getType() != type || !StoreDao.purchase(user.getId(), product)) {
            webConnection.send("");
            return;
        }

        TransactionDao.createTransaction(user.getId(), "0", "0", product.getAmount(),
                "Web store: " + product.getName() + " purchase", product.getPrice(), 0, true);

        if (product.getPrice() > 0) {
            RconUtil.sendCommand(RconHeader.REFRESH_CREDITS, Map.of("userId", user.getId()));
        }

        webConnection.send("OK");
    }
}
