package org.alexdev.http.kepler.game.stickers;

/**
 * Web store category (cms_stickers_categories): type 1 = stickers, 2 = backgrounds, 3 = notes.
 */
public record StickerCategory(int id, String name, int minRank, int categoryType) {
    public static final int STICKER_CATEGORY_TYPE = 1;
    public static final int BACKGROUND_CATEGORY_TYPE = 2;

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
