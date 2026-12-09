package org.alexdev.kepler.game.player.statistics;

/**
 * Counters in users_statistics, the name is the column.
 */
public enum PlayerStatistic {
    ONLINE_TIME("online_time"),
    BATTLEBALL_GAMES_WON("battleball_games_won"),
    SNOWSTORM_GAMES_WON("snowstorm_games_won"),
    GUIDED_BY("guided_by"),
    GUIDED_AT_ONLINE_TIME("guided_at_online_time"),
    PLAYERS_GUIDED("players_guided");

    private final String column;

    PlayerStatistic(String column) {
        this.column = column;
    }

    public String getColumn() {
        return column;
    }
}
