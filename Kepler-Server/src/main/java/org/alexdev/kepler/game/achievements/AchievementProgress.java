package org.alexdev.kepler.game.achievements;

import org.alexdev.kepler.game.achievements.user.UserAchievement;
import org.alexdev.kepler.game.player.Player;

public interface AchievementProgress {
    /**
     * Update the progress of the user achievement.
     *
     * @return true, if the progress changed and should be saved
     */
    boolean tryProgress(Player player, UserAchievement userAchievement, AchievementInfo achievementInfo);
}
