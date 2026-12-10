package org.alexdev.kepler.game.badges;

import org.alexdev.kepler.dao.mysql.BadgeDao;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.room.Room;
import org.alexdev.kepler.messages.outgoing.rooms.badges.AVAILABLE_BADGES;
import org.alexdev.kepler.messages.outgoing.rooms.badges.USER_BADGE;

import java.util.List;

/**
 * Badges of one user. v14 shows a single badge, so the selection stays in users.badge/badge_active
 * and the owned badges are users_badges plus rank_badges (both kept in {@link PlayerDetails}).
 */
public class BadgeManager {
    private final Player player;
    private final PlayerDetails details;

    public BadgeManager(Player player) {
        this.player = player;
        this.details = player.getDetails();
    }

    /**
     * Badge manager for a user that is not online, loads the badges from the database.
     *
     * @param details the user details
     */
    public BadgeManager(PlayerDetails details) {
        this.player = null;
        this.details = details;
        this.details.loadBadges();
    }

    /**
     * Send the badge list to the player and the shown badge to the room, if the player is online.
     */
    public void refreshBadges() {
        if (this.player == null) {
            return;
        }

        this.player.send(new AVAILABLE_BADGES(this.details));

        Room room = this.player.getRoomUser().getRoom();

        if (room != null) {
            room.send(new USER_BADGE(this.player.getRoomUser().getInstanceId(), this.details));
        }
    }

    public boolean hasBadge(String badgeCode) {
        return this.details.getBadges().contains(badgeCode);
    }

    /**
     * Add a badge, persist it and refresh the client.
     *
     * @param badgeCode the badge to add
     * @param badgeRemove the badge it replaces (e.g. a lower level), or null
     * @return true, if the badge was added
     */
    public boolean tryAddBadge(String badgeCode, String badgeRemove) {
        if (this.hasBadge(badgeCode)) {
            return false;
        }

        // An upgraded level keeps the selection the old level had
        boolean wasSelected = badgeRemove != null && badgeRemove.equals(this.details.getCurrentBadge());

        if (badgeRemove != null) {
            this.deleteBadge(badgeRemove);
        }

        this.details.getBadges().add(badgeCode);
        BadgeDao.addBadge(this.details.getId(), badgeCode);

        if (wasSelected) {
            this.details.setCurrentBadge(badgeCode);
            this.details.setShowBadge(true);
            BadgeDao.saveCurrentBadge(this.details);
        }

        this.refreshBadges();
        return true;
    }

    /**
     * Remove a badge, persist it and refresh the client.
     *
     * @param badgeCode the badge to remove
     * @return true, if the user had the badge
     */
    public boolean removeBadge(String badgeCode) {
        if (!this.deleteBadge(badgeCode)) {
            return false;
        }

        this.refreshBadges();
        return true;
    }

    private boolean deleteBadge(String badgeCode) {
        if (!this.details.getBadges().remove(badgeCode)) {
            return false;
        }

        BadgeDao.removeBadge(this.details.getId(), badgeCode);

        if (badgeCode.equals(this.details.getCurrentBadge())) {
            this.details.setCurrentBadge("");
            this.details.setShowBadge(false);
            BadgeDao.saveCurrentBadge(this.details);
        }

        return true;
    }

    public List<String> getBadges() {
        return this.details.getBadges();
    }
}
