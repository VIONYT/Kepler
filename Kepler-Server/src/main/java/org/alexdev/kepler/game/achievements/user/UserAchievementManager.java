package org.alexdev.kepler.game.achievements.user;

import org.alexdev.kepler.dao.mysql.AchievementDao;
import org.alexdev.kepler.game.achievements.AchievementInfo;
import org.alexdev.kepler.game.achievements.AchievementManager;
import org.alexdev.kepler.game.achievements.AchievementType;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.player.PlayerDetails;

import java.util.Comparator;
import java.util.List;

public class UserAchievementManager {
    private int playerId;
    private long previousLogin;
    private List<UserAchievement> userAchievements;

    /**
     * Load the user achievements, must be called before the login updates users.last_login.
     *
     * @param details the player to load
     */
    public void loadAchievements(PlayerDetails details) {
        this.playerId = details.getId();
        this.previousLogin = details.getLastLogin();
        this.userAchievements = AchievementDao.getUserAchievements(this.playerId);
    }

    /**
     * Find the level of the achievement the user is working on, creating it if needed.
     *
     * @param achievementType the achievement type
     * @return the user achievement, or null if every level is completed (or none is enabled)
     */
    public UserAchievement locateAchievement(AchievementType achievementType) {
        if (this.userAchievements == null) {
            return null;
        }

        UserAchievement latestAchievement = this.userAchievements.stream()
                .filter(ach -> ach.getAchievementInfo() != null && ach.getAchievementInfo().getName().equals(achievementType.getName()))
                .max(Comparator.comparingInt(ach -> ach.getAchievementInfo().getLevel()))
                .orElse(null);

        AchievementInfo nextAchievement;
        int progress = 0;

        if (latestAchievement == null) {
            nextAchievement = AchievementManager.getInstance().locateAchievement(achievementType, 1);
        } else if (latestAchievement.getProgress() < latestAchievement.getAchievementInfo().getProgressRequired()) {
            return latestAchievement;
        } else {
            nextAchievement = AchievementManager.getInstance().locateAchievement(achievementType, latestAchievement.getAchievementInfo().getLevel() + 1);
            progress = latestAchievement.getProgress(); // Levels are cumulative (5, 15, 30 rooms...), so the next level continues from here
        }

        if (nextAchievement == null) {
            return null;
        }

        var userAchievement = new UserAchievement(nextAchievement.getId(), progress);
        AchievementDao.newUserAchievement(this.playerId, userAchievement);

        this.userAchievements.add(userAchievement);
        return userAchievement;
    }

    /**
     * Process the achievements checked on every login.
     */
    public void processAchievements(Player player) {
        AchievementManager.getInstance().tryProgress(AchievementType.ACHIEVEMENT_LOGIN, player);
        AchievementManager.getInstance().tryProgress(AchievementType.ACHIEVEMENT_HAPPYHOUR, player);

        // Old accounts can complete several levels at once
        while (AchievementManager.getInstance().tryProgress(AchievementType.ACHIEVEMENT_REGISTRATION_DURATION, player));
    }

    /**
     * Get the time of the login before this one (users.last_login), as unix timestamp.
     */
    public long getPreviousLogin() {
        return previousLogin;
    }
}
