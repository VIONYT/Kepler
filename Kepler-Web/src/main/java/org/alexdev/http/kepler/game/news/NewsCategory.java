package org.alexdev.http.kepler.game.news;

/**
 * News category (table article_categories), shown under /articles/category/{index}.
 */
public class NewsCategory {
    private final int id;
    private final String label;
    private final String index;

    public NewsCategory(int id, String label, String index) {
        this.id = id;
        this.label = label;
        this.index = index;
    }

    public int getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public String getIndex() {
        return index;
    }
}
