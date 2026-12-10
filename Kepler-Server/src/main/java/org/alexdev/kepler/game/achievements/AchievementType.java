package org.alexdev.kepler.game.achievements;

import org.alexdev.kepler.game.achievements.progressions.*;

/**
 * Achievements the v14 server can trigger. Upstream also has HC (v14 already computes HC1/HC2),
 * ACH_AvatarTags, GL (guides), ACH_Student and ACH_EmailVerification, whose events do not exist here.
 */
public enum AchievementType {
    ACHIEVEMENT_LOOKS("ACH_AvatarLooks", new AchievementAvatarLooks(), true),
    ACHIEVEMENT_MOTTO("ACH_Motto", new AchievementMotto(), true),
    ACHIEVEMENT_GRADUATE("ACH_Graduate", new AchievementGraduate(), true),
    ACHIEVEMENT_HAPPYHOUR("ACH_HappyHour", new AchievementHappyHour(), true),
    ACHIEVEMENT_REGISTRATION_DURATION("ACH_RegistrationDuration", new AchievementRegistrationDuration(), true),
    ACHIEVEMENT_ROOMENTRY("ACH_RoomEntry", new AchievementRoomEntry(), true),
    ACHIEVEMENT_LOGIN("ACH_Login", new AchievementLogin(), true),
    ACHIEVEMENT_GAME_PLAYED("ACH_GamePlayed", new AchievementGamePlayed(), true);

    private final String achievementName;
    private final AchievementProgress achievementProgressor;
    private final boolean removePreviousAchievement;

    AchievementType(String achievementName, AchievementProgress achievementProgressor, boolean removePreviousAchievement) {
        this.achievementName = achievementName;
        this.achievementProgressor = achievementProgressor;
        this.removePreviousAchievement = removePreviousAchievement;
    }

    public String getName() {
        return achievementName;
    }

    public AchievementProgress getProgressor() {
        return achievementProgressor;
    }

    public boolean hasRemovePreviousAchievement() {
        return removePreviousAchievement;
    }
}
