package org.alexdev.kepler.game.ads;

public class Advertisement {
    private final int roomId;
    private final String image;
    private final String url;

    public Advertisement(int roomId, String image, String url) {
        this.roomId = roomId;
        this.image = image;
        this.url = url;
    }

    public int getRoomId() {
        return roomId;
    }

    public String getImage() {
        return image;
    }

    public String getUrl() {
        return url;
    }
}
