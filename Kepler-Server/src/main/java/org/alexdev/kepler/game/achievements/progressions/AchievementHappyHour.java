package org.alexdev.kepler.game.achievements.progressions;

import org.alexdev.kepler.game.achievements.AchievementInfo;
import org.alexdev.kepler.game.achievements.AchievementProgress;
import org.alexdev.kepler.game.achievements.user.UserAchievement;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

public class AchievementHappyHour implements AchievementProgress {
    @Override
    public boolean tryProgress(Player player, UserAchievement userAchievement, AchievementInfo achievementInfo) {
        if (!isHappyHour()) {
            return false;
        }

        userAchievement.setProgress(achievementInfo.getProgressRequired());
        return true;
    }

    /**
     * Check the happy.hour.weekday/weekend.start/end settings (HH:mm:ss, windows across midnight are not supported).
     */
    public static boolean isHappyHour() {
        LocalDateTime now = LocalDateTime.now();
        DayOfWeek day = now.getDayOfWeek();
        String key = (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) ? "weekend" : "weekday";

        try {
            LocalTime start = LocalTime.parse(GameConfiguration.getInstance().getString("happy.hour." + key + ".start"));
            LocalTime end = LocalTime.parse(GameConfiguration.getInstance().getString("happy.hour." + key + ".end"));

            return !now.toLocalTime().isBefore(start) && now.toLocalTime().isBefore(end);
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
