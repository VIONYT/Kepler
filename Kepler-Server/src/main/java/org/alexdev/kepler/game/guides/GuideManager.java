package org.alexdev.kepler.game.guides;

import org.alexdev.kepler.dao.mysql.AlertsDao;
import org.alexdev.kepler.dao.mysql.PlayerStatisticsDao;
import org.alexdev.kepler.dao.mysql.TutorialDao;
import org.alexdev.kepler.game.GameScheduler;
import org.alexdev.kepler.game.alerts.AlertType;
import org.alexdev.kepler.game.messenger.MessengerUser;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.player.PlayerManager;
import org.alexdev.kepler.game.player.statistics.PlayerStatistic;
import org.alexdev.kepler.messages.outgoing.messenger.ADD_FRIEND;
import org.alexdev.kepler.messages.outgoing.user.ALERT;
import org.alexdev.kepler.messages.outgoing.welcomingparty.INVITATION;
import org.alexdev.kepler.messages.outgoing.welcomingparty.INVITATION_EXPIRED;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Welcoming party (v14 guide program): newbies in their own room invite the online guides
 * (members of the group guides.group.id), the first guide who accepts is sent to the room.
 */
public class GuideManager {
    private static GuideManager instance;

    /**
     * Get if the player is a guide, a member or owner of the guide group.
     *
     * @param player the player to check
     * @return true, if successful
     */
    public boolean isGuide(Player player) {
        int guideGroupId = GameConfiguration.getInstance().getInteger("guides.group.id");
        return guideGroupId > 0 && player.getJoinedGroup(guideGroupId) != null;
    }

    /**
     * Get if the player can invite guides: the program is enabled and the player hasn't finished
     * the tutorial yet (also set once a guide came by).
     *
     * @param player the player to check
     * @return true, if successful
     */
    public boolean isGuidable(Player player) {
        return GameConfiguration.getInstance().getInteger("guides.group.id") > 0 && !player.getDetails().isTutorialFinished();
    }

    /**
     * Get the online guides who can take this newbie.
     *
     * @param newb the newbie
     * @return the guides
     */
    public List<Player> getGuidesAvailable(Player newb) {
        return PlayerManager.getInstance().getPlayers().stream()
                .filter(guide -> guide != newb && guide.getMessenger() != null && this.isGuide(guide) && !guide.getMessenger().isFriendsLimitReached())
                .toList();
    }

    /**
     * Send the newbie's invitation to all available guides, it expires after guide.search.timeout.minutes.
     *
     * @param newb the newbie
     * @return false, if no guide is available
     */
    public boolean invite(Player newb) {
        List<Player> guides = this.getGuidesAvailable(newb);

        if (guides.isEmpty()) {
            return false;
        }

        long since = System.currentTimeMillis();
        newb.getGuideManager().getWaitingSince().set(since);

        for (Player guide : guides) {
            guide.getGuideManager().getInvites().add(newb.getDetails().getId());
            guide.send(new INVITATION(newb.getDetails()));
        }

        GameScheduler.getInstance().getService().schedule(() -> {
            if (newb.getGuideManager().getWaitingSince().compareAndSet(since, 0)) {
                this.removeInvites(newb);
                newb.send(new INVITATION_EXPIRED());
            }
        }, Math.max(1, GameConfiguration.getInstance().getInteger("guide.search.timeout.minutes")), TimeUnit.MINUTES);

        return true;
    }

    /**
     * Stop the newbie's pending invitation.
     *
     * @param newb the newbie
     * @return true, if there was one (only one caller gets true, so only one guide can accept)
     */
    public boolean cancelInvitation(Player newb) {
        if (newb.getGuideManager().getWaitingSince().getAndSet(0) == 0) {
            return false;
        }

        this.removeInvites(newb);
        return true;
    }

    private void removeInvites(Player newb) {
        for (Player guide : PlayerManager.getInstance().getPlayers()) {
            guide.getGuideManager().getInvites().remove(newb.getDetails().getId());
        }
    }

    /**
     * The guide accepted the newbie's invitation: both become friends and the newbie is marked as
     * guided, so the guide is credited once the newbie has been online for guide.completion.minutes.
     *
     * @param guide the guide
     * @param newb the newbie
     */
    public void guideFound(Player guide, Player newb) {
        newb.getDetails().setTutorialFinished(true);
        TutorialDao.updateTutorialMode(newb.getDetails().getId(), true);
        PlayerStatisticsDao.setStatistic(newb.getDetails().getId(), PlayerStatistic.GUIDED_BY, guide.getDetails().getId());

        // Two-way friendship like MESSENGER_ACCEPTBUDDY
        if (!newb.getMessenger().hasFriend(guide.getDetails().getId())) {
            MessengerUser guideBuddy = guide.getMessenger().getMessengerUser();
            newb.getMessenger().addFriend(guideBuddy);
            newb.send(new ADD_FRIEND(guideBuddy, newb));
        }

        if (!guide.getMessenger().hasFriend(newb.getDetails().getId())) {
            MessengerUser newbBuddy = newb.getMessenger().getMessengerUser();
            guide.getMessenger().addFriend(newbBuddy);
            guide.send(new ADD_FRIEND(newbBuddy, guide));
        }
    }

    /**
     * On login of a guided newbie: credit the guide (users_statistics.players_guided) once the newbie
     * has been online long enough, or drop it if they're no longer friends.
     *
     * @param newb the newbie
     */
    public void checkGuided(Player newb) {
        int userId = newb.getDetails().getId();
        int guideId = (int) PlayerStatisticsDao.getStatistic(userId, PlayerStatistic.GUIDED_BY);

        if (guideId <= 0) {
            return;
        }

        if (!newb.getMessenger().hasFriend(guideId)) {
            PlayerStatisticsDao.setStatistic(userId, PlayerStatistic.GUIDED_BY, 0);
            return;
        }

        long onlineMinutes = TimeUnit.SECONDS.toMinutes(PlayerStatisticsDao.getStatistic(userId, PlayerStatistic.ONLINE_TIME));

        if (onlineMinutes < GameConfiguration.getInstance().getInteger("guide.completion.minutes")) {
            return;
        }

        PlayerStatisticsDao.setStatistic(userId, PlayerStatistic.GUIDED_BY, 0);
        PlayerStatisticsDao.incrementStatistic(guideId, PlayerStatistic.PLAYERS_GUIDED, 1);

        Player guide = PlayerManager.getInstance().getPlayerById(guideId);

        String message = "You have just completed guiding " + newb.getDetails().getName() + "! You have now guided a total of " +
                PlayerStatisticsDao.getStatistic(guideId, PlayerStatistic.PLAYERS_GUIDED) + " players.";

        if (guide != null) {
            guide.send(new ALERT(message));
        } else {
            AlertsDao.createAlert(guideId, AlertType.TUTOR_SCORE, message); // shown on the guide's next login
        }
    }

    /**
     * Gets the instance
     *
     * @return the instance
     */
    public static GuideManager getInstance() {
        if (instance == null) {
            instance = new GuideManager();
        }

        return instance;
    }
}
