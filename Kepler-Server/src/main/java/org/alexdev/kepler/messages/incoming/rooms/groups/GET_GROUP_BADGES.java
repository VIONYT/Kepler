package org.alexdev.kepler.messages.incoming.rooms.groups;

import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.messages.outgoing.rooms.groups.GROUP_BADGES;
import org.alexdev.kepler.messages.types.MessageEvent;
import org.alexdev.kepler.server.netty.streams.NettyRequest;

import java.util.HashMap;

public class GET_GROUP_BADGES implements MessageEvent {
    @Override
    public void handle(Player player, NettyRequest reader) {
        if (player.getRoomUser().getRoom() == null) {
            return;
        }

        HashMap<Integer, String> groupBadges = new HashMap<>();

        for (Player roomPlayer : player.getRoomUser().getRoom().getEntityManager().getPlayers()) {
            var group = roomPlayer.getJoinedGroup(roomPlayer.getDetails().getFavouriteGroupId());

            if (group != null) {
                groupBadges.put(group.getId(), group.getBadge());
            }
        }

        player.send(new GROUP_BADGES(groupBadges));
    }
}
