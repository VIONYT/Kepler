package org.alexdev.http.kepler.game.stickers;

/**
 * cms_stickers_catalogue.type. Group widgets (5) belong to group pages (cms_stickers.user_id 0, group_id set).
 */
public enum StickerType {
    STICKER(1),
    HOME_WIDGET(2),
    NOTE(3),
    BACKGROUND(4),
    GROUP_WIDGET(5);

    private final int typeId;

    StickerType(int typeId) {
        this.typeId = typeId;
    }

    public static StickerType getByType(int type) {
        for (StickerType stickerType : values()) {
            if (stickerType.typeId == type) {
                return stickerType;
            }
        }

        return null;
    }

    public int getTypeId() {
        return typeId;
    }
}
