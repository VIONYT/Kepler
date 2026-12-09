package org.alexdev.kepler.game.achievements.progressions;

import org.alexdev.kepler.dao.mysql.AchievementDao;
import org.alexdev.kepler.game.achievements.AchievementInfo;
import org.alexdev.kepler.game.achievements.AchievementProgress;
import org.alexdev.kepler.game.achievements.user.UserAchievement;
import org.alexdev.kepler.game.player.Player;

public class AchievementRegistrationDuration implements AchievementProgress {
    @Override
    public boolean tryProgress(Player player, UserAchievement userAchievement, AchievementInfo achievementInfo) {
        int daysSinceJoined = AchievementDao.getRegistrationDays(player.getDetails().getId());

        if (daysSinceJoined >= achievementInfo.getProgressRequired()) {
            userAchievement.setProgress(achievementInfo.getProgressRequired());
            return true;
        }

        return false;
    }
}
