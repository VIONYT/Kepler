package org.alexdev.kepler.game.player.guides;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Welcoming party state of one player (in memory only).
 */
public class PlayerGuideManager {
    private final Set<Integer> invites; // As guide: newbies who invited this player
    private final AtomicLong waitingSince; // As newbie: time (ms) of the pending invitation, 0 if none

    public PlayerGuideManager() {
        this.invites = ConcurrentHashMap.newKeySet();
        this.waitingSince = new AtomicLong();
    }

    public Set<Integer> getInvites() {
        return invites;
    }

    public AtomicLong getWaitingSince() {
        return waitingSince;
    }
}
