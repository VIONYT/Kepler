package org.alexdev.kepler.game.catalogue.collectables;

import org.alexdev.kepler.dao.mysql.CollectablesDao;
import org.alexdev.kepler.game.catalogue.CatalogueItem;
import org.alexdev.kepler.game.catalogue.CatalogueManager;
import org.alexdev.kepler.util.DateUtil;

public class CollectableData {
    private int currentPosition;
    private long expiry;
    private final long lifetime;

    private final int collectablesStorePage;
    private final int collectablesAdminPage;

    private final String[] classNames;

    public CollectableData(int collectablesStorePage, int collectablesAdminPage, long expiry, long lifetime, int currentPosition, String[] classNames) {
        this.collectablesStorePage = collectablesStorePage;
        this.collectablesAdminPage = collectablesAdminPage;
        this.expiry = expiry;
        this.lifetime = lifetime;
        this.classNames = classNames;
        this.currentPosition = Math.floorMod(currentPosition, classNames.length); // tolerate a hand-edited position
    }

    /**
     * The method for checking if the next collectable is due.
     */
    public void checkCycle() {
        if (this.expiry == 0) { // not started yet: show current_position for a full lifetime first
            this.expiry = DateUtil.getCurrentTimeSeconds() + this.lifetime;
            CollectablesDao.saveData(this.collectablesStorePage, this.currentPosition, this.expiry);
            return;
        }

        if (DateUtil.getCurrentTimeSeconds() <= this.expiry) {
            return;
        }

        this.currentPosition = (this.currentPosition + 1) % this.classNames.length;
        this.expiry = DateUtil.getCurrentTimeSeconds() + this.lifetime;
        CollectablesDao.saveData(this.collectablesStorePage, this.currentPosition, this.expiry);
    }

    /**
     * Gets the catalogue item of the active collectable, looked up by sprite on the admin page.
     *
     * @return the catalogue item, or null if no visible item on the admin page has that sprite
     */
    public CatalogueItem getActiveItem() {
        String className = this.classNames[this.currentPosition].trim();

        for (CatalogueItem item : CatalogueManager.getInstance().getCataloguePageItems(this.collectablesAdminPage)) {
            if (item.getDefinition() != null && item.getDefinition().getSprite().equals(className)) {
                return item;
            }
        }

        return null;
    }

    public int getCollectablesStorePage() {
        return collectablesStorePage;
    }

    public int getCollectablesAdminPage() {
        return collectablesAdminPage;
    }
}
