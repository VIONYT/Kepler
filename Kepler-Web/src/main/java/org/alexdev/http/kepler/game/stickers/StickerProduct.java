package org.alexdev.http.kepler.game.stickers;

/**
 * Web store product (cms_stickers_catalogue). data is the css name from the web-gallery (s_/b_/w_ prefix added here).
 */
public record StickerProduct(int id, String name, String description, int minRank, String data, int price, int amount,
                             int categoryId, StickerType type) {
    public String getCssClass() {
        if (this.type == null) {
            return "";
        }

        return switch (this.type) {
            case STICKER -> "s_" + this.data + "_pre";
            case BACKGROUND -> "b_" + this.data + "_pre";
            case NOTE -> "commodity_" + this.data + "_pre";
            case HOME_WIDGET, GROUP_WIDGET -> "w_" + this.data + "_pre";
        };
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getData() {
        return data;
    }

    public int getPrice() {
        return price;
    }

    public int getAmount() {
        return amount;
    }

    public StickerType getType() {
        return type;
    }
}
