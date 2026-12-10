package org.alexdev.kepler.game.achievements;

import org.alexdev.kepler.dao.mysql.AchievementDao;
import org.alexdev.kepler.game.achievements.user.UserAchievement;
import org.alexdev.kepler.game.player.Player;

import java.util.Map;

public class AchievementManager {
    private static AchievementManager instance;
    private final Map<Integer, AchievementInfo> achievements;

    public AchievementManager() {
        this.achievements = AchievementDao.getAchievements();
    }

    /**
     * Progress the achievement of a player and give the badge when the level is completed.
     * v14 has no achievements window, the client only sees the badge appear in the badge list.
     *
     * @param achievementType the type of achievement
     * @param player the player to handle for
     * @return true, if a level was completed
     */
    public boolean tryProgress(AchievementType achievementType, Player player) {
        synchronized (player.getAchievementManager()) {
            UserAchievement userAchievement = player.getAchievementManager().locateAchievement(achievementType);

            if (userAchievement == null) {
                return false;
            }

            AchievementInfo achievementInfo = userAchievement.getAchievementInfo();

            if (!achievementType.getProgressor().tryProgress(player, userAchievement, achievementInfo)) {
                return false;
            }

            AchievementDao.saveUserAchievement(player.getDetails().getId(), userAchievement);

            if (userAchievement.getProgress() < achievementInfo.getProgressRequired()) {
                return false;
            }

            AchievementInfo previousAchievement = this.locateAchievement(achievementType, achievementInfo.getLevel() - 1);
            String badgeRemove = (previousAchievement != null && achievementType.hasRemovePreviousAchievement()) ? previousAchievement.getBadgeCode() : null;

            player.getBadgeManager().tryAddBadge(achievementInfo.getBadgeCode(), badgeRemove);
            return true;
        }
    }

    /**
     * Locate achievement by level.
     *
     * @param achievementType the type of the achievement
     * @param level the level
     * @return the achievement found, or null
     */
    public AchievementInfo locateAchievement(AchievementType achievementType, int level) {
        for (AchievementInfo achievementInfo : this.achievements.values()) {
            if (achievementInfo.getName().equals(achievementType.getName()) && achievementInfo.getLevel() == level) {
                return achievementInfo;
            }
        }

        return null;
    }

    public AchievementInfo getAchievement(int achievementId) {
        return this.achievements.get(achievementId);
    }

    public static AchievementManager getInstance() {
        if (instance == null) {
            instance = new AchievementManager();
        }

        return instance;
    }

    public static void reset() {
        instance = null;
        getInstance();
    }
}
