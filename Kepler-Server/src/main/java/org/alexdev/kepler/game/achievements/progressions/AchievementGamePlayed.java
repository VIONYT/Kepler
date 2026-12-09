package org.alexdev.kepler.game.achievements.progressions;

import org.alexdev.kepler.game.achievements.AchievementInfo;
import org.alexdev.kepler.game.achievements.AchievementProgress;
import org.alexdev.kepler.game.achievements.user.UserAchievement;
import org.alexdev.kepler.game.player.Player;

/**
 * Called once per finished game, the progress is the number of games played.
 */
public class AchievementGamePlayed implements AchievementProgress {
    @Override
    public boolean tryProgress(Player player, UserAchievement userAchievement, AchievementInfo achievementInfo) {
        userAchievement.setProgress(Math.min(userAchievement.getProgress() + 1, achievementInfo.getProgressRequired()));
        return true;
    }
}
