package org.alexdev.http.kepler.game.stickers;

import org.alexdev.http.kepler.dao.StoreDao;

import java.util.Comparator;
import java.util.List;

/**
 * Caches the web store catalogue and categories (reloaded by the watchdog).
 */
public class StickerManager {
    private static volatile List<StickerProduct> products = List.of();
    private static volatile List<StickerCategory> categories = List.of();

    /**
     * Load catalogue and categories from the database.
     */
    public static void reload() {
        categories = StoreDao.getCategories();
        products = StoreDao.getCatalogue();
    }

    /**
     * Categories of a type that the rank may see, sorted by name.
     */
    public static List<StickerCategory> getCategories(int rank, int categoryType) {
        return categories.stream().filter(c -> c.categoryType() == categoryType && rank >= c.minRank())
                .sorted(Comparator.comparing(StickerCategory::name)).toList();
    }

    /**
     * Category by id, or null if missing or the rank may not see it.
     */
    public static StickerCategory getCategory(int id, int rank) {
        return categories.stream().filter(c -> c.id() == id && rank >= c.minRank()).findFirst().orElse(null);
    }

    /**
     * Products of a category, in id order.
     */
    public static List<StickerProduct> getProducts(int categoryId) {
        return products.stream().filter(p -> p.categoryId() == categoryId).toList();
    }

    /**
     * A product the rank may buy (product and category rank checked), or null.
     */
    public static StickerProduct getBuyableProduct(int productId, int rank) {
        StickerProduct product = getProduct(productId);

        if (product == null || rank < product.minRank() || product.price() < 0 || product.amount() < 1
                || getCategory(product.categoryId(), rank) == null) {
            return null;
        }

        return product;
    }

    public static StickerProduct getProduct(int productId) {
        return products.stream().filter(p -> p.id() == productId).findFirst().orElse(null);
    }

    public static StickerProduct getProductByData(String data, StickerType type) {
        return products.stream().filter(p -> p.type() == type && p.data().equalsIgnoreCase(data)).findFirst().orElse(null);
    }

    /**
     * Css skin name of a widget/note skin id (edit menu). Unknown ids have no skin.
     */
    public static String getSkin(int skinId) {
        return switch (skinId) {
            case 1 -> "defaultskin";
            case 2 -> "speechbubbleskin";
            case 3 -> "metalskin";
            case 4 -> "noteitskin";
            case 5 -> "notepadskin";
            case 6 -> "goldenskin";
            case 7 -> "hc_machineskin";
            case 8 -> "hc_pillowskin";
            default -> "nakedskin";
        };
    }
}
