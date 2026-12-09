package org.alexdev.http.kepler.game.news;

import org.alexdev.http.kepler.dao.NewsDao;

import java.util.Map;

/**
 * Caches the news categories (reloaded by the watchdog).
 */
public class NewsManager {
    private static volatile Map<Integer, NewsCategory> categories = Map.of();

    /**
     * Load the categories from the database.
     */
    public static void reload() {
        categories = NewsDao.getCategories();
    }

    /**
     * Get category by id.
     *
     * @param categoryId the id
     * @return the category, or null
     */
    public static NewsCategory getCategoryById(int categoryId) {
        return categories.get(categoryId);
    }

    /**
     * Get category by its url index (e.g. "events"), case-insensitive.
     *
     * @param index the index
     * @return the category, or null
     */
    public static NewsCategory getCategoryByIndex(String index) {
        return categories.values().stream().filter(category -> category.getIndex().equalsIgnoreCase(index)).findFirst().orElse(null);
    }
}
