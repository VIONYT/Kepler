package org.alexdev.kepler.game.ads;

import org.alexdev.kepler.dao.mysql.AdvertisementsDao;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class AdManager {
    private static AdManager instance;
    private final Map<Integer, List<Advertisement>> ads;

    public AdManager() {
        this.ads = AdvertisementsDao.getAds();
    }

    /**
     * Get a random enabled ad for the room.
     *
     * @param roomId the room id
     * @return the ad, or null if the room has none
     */
    public Advertisement getRandomAd(int roomId) {
        List<Advertisement> advertisements = this.ads.get(roomId);

        if (advertisements == null || advertisements.isEmpty()) {
            return null;
        }

        return advertisements.get(ThreadLocalRandom.current().nextInt(advertisements.size()));
    }

    /**
     * Get the {@link AdManager} instance
     *
     * @return the ad manager instance
     */
    public static AdManager getInstance() {
        if (instance == null) {
            instance = new AdManager();
        }

        return instance;
    }

    /**
     * Resets the ad manager singleton.
     */
    public static void reset() {
        instance = null;
        AdManager.getInstance();
    }
}
