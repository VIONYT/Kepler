package org.alexdev.kepler.game.achievements.progressions;

import org.alexdev.kepler.game.achievements.AchievementInfo;
import org.alexdev.kepler.game.achievements.AchievementProgress;
import org.alexdev.kepler.game.achievements.user.UserAchievement;
import org.alexdev.kepler.game.player.Player;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Called once per login, the progress is the number of days logged in a row.
 * shortcut: uses users.last_online, which logout also writes, so a session across midnight does not count that day; store the last login day if this matters.
 */
public class AchievementLogin implements AchievementProgress {
    @Override
    public boolean tryProgress(Player player, UserAchievement userAchievement, AchievementInfo achievementInfo) {
        long previousLogin = player.getAchievementManager().getPreviousLogin();
        LocalDate lastDay = LocalDate.ofInstant(Instant.ofEpochSecond(previousLogin), ZoneId.systemDefault());
        long daysBetween = ChronoUnit.DAYS.between(lastDay, LocalDate.now());

        int progress;

        if (previousLogin > 0 && daysBetween == 0) {
            if (userAchievement.getProgress() > 0) {
                return false; // Already counted today
            }

            progress = 1;
        } else if (previousLogin > 0 && daysBetween == 1) {
            progress = userAchievement.getProgress() + 1;
        } else {
            progress = 1; // First login or the streak was broken
        }

        userAchievement.setProgress(Math.min(progress, achievementInfo.getProgressRequired()));
        return true;
    }
}
