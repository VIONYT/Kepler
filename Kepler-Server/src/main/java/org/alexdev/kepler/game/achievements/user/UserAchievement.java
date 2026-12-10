package org.alexdev.kepler.game.achievements.user;

import org.alexdev.kepler.game.achievements.AchievementInfo;
import org.alexdev.kepler.game.achievements.AchievementManager;

public class UserAchievement {
    private final int achievementId;
    private int progress;

    public UserAchievement(int achievementId, int progress) {
        this.achievementId = achievementId;
        this.progress = progress;
    }

    public int getAchievementId() {
        return achievementId;
    }

    /**
     * Get the achievement information, null if the achievement was disabled.
     */
    public AchievementInfo getAchievementInfo() {
        return AchievementManager.getInstance().getAchievement(this.achievementId);
    }

    public int getProgress() {
        return progress;
    }

    public void setProgress(int progress) {
        this.progress = progress;
    }
}
