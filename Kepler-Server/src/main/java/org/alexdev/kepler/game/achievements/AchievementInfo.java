package org.alexdev.kepler.game.achievements;

public class AchievementInfo {
    private final int id;
    private final String name;
    private final int level;
    private final int progressRequired;

    public AchievementInfo(int id, String name, int level, int progressRequired) {
        this.id = id;
        this.name = name;
        this.level = level;
        this.progressRequired = progressRequired;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getLevel() {
        return level;
    }

    public int getProgressRequired() {
        return progressRequired;
    }

    /**
     * The badge given for this level, e.g. ACH_Login3.
     */
    public String getBadgeCode() {
        return this.name + this.level;
    }
}
