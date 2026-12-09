package org.alexdev.kepler.game.games;

import org.alexdev.kepler.dao.mysql.GameDao;
import org.alexdev.kepler.dao.mysql.PlayerStatisticsDao;
import org.alexdev.kepler.game.achievements.AchievementManager;
import org.alexdev.kepler.game.achievements.AchievementType;
import org.alexdev.kepler.game.games.enums.GameType;
import org.alexdev.kepler.game.games.history.GameHistory;
import org.alexdev.kepler.game.games.player.GamePlayer;
import org.alexdev.kepler.game.games.player.GameTeam;
import org.alexdev.kepler.game.player.statistics.PlayerStatistic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class GameFinishTask implements Runnable {
    private final List<GamePlayer> players;
    private final Map<Integer, GameTeam> teams;
    private final GameType gameType;

    public GameFinishTask(GameType gameType, GameHistory gameHistory, List<GamePlayer> players, Map<Integer, GameTeam> teams) {
        this.gameType = gameType;
        this.players = players;
        this.teams = teams;
    }


    @Override
    public void run() {
        var sortedTeamList = new ArrayList<>(this.teams.values());
        sortedTeamList.sort(Comparator.comparingInt(GameTeam::getPoints).reversed());

        for (GamePlayer gamePlayer : this.players) {
            GameDao.increasePoints(gamePlayer.getPlayer().getDetails(), this.gameType, gamePlayer.getScore());
            AchievementManager.getInstance().tryProgress(AchievementType.ACHIEVEMENT_GAME_PLAYED, gamePlayer.getPlayer());
        }

        var wonStatistic = this.gameType == GameType.BATTLEBALL ? PlayerStatistic.BATTLEBALL_GAMES_WON : PlayerStatistic.SNOWSTORM_GAMES_WON;

        for (GamePlayer winner : getWinners(sortedTeamList, this.players)) {
            PlayerStatisticsDao.incrementStatistic(winner.getUserId(), wonStatistic, 1);
        }
    }

    /**
     * The players of the team with the most points, or the best player if everyone is in one team.
     * Nobody wins a draw or a game without points.
     */
    static List<GamePlayer> getWinners(List<GameTeam> sortedTeamList, List<GamePlayer> players) {
        if (sortedTeamList.size() == 1) {
            var sortedPlayers = new ArrayList<>(players);
            sortedPlayers.sort(Comparator.comparingInt(GamePlayer::getScore).reversed());

            if (sortedPlayers.isEmpty() || sortedPlayers.get(0).getScore() <= 0 || (sortedPlayers.size() > 1 && sortedPlayers.get(0).getScore() == sortedPlayers.get(1).getScore())) {
                return List.of();
            }

            return List.of(sortedPlayers.get(0));
        }

        if (sortedTeamList.size() < 2 || sortedTeamList.get(0).getPoints() <= 0 || sortedTeamList.get(0).getPoints() == sortedTeamList.get(1).getPoints()) {
            return List.of();
        }

        int winningTeamId = sortedTeamList.get(0).getId();
        return players.stream().filter(p -> p.getTeamId() == winningTeamId).toList();
    }
}
