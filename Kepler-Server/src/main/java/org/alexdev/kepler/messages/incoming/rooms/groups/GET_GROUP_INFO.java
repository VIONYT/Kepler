package org.alexdev.kepler.messages.incoming.rooms.groups;

import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.messages.outgoing.rooms.groups.GROUP_INFO;
import org.alexdev.kepler.messages.types.MessageEvent;
import org.alexdev.kepler.server.netty.streams.NettyRequest;

public class GET_GROUP_INFO implements MessageEvent {
    @Override
    public void handle(Player player, NettyRequest reader) {
        if (player.getRoomUser().getRoom() == null) {
            return;
        }

        int groupId = reader.readInt();

        // Only groups of someone in the room can be clicked
        for (Player roomPlayer : player.getRoomUser().getRoom().getEntityManager().getPlayers()) {
            var group = roomPlayer.getJoinedGroup(groupId);

            if (group != null) {
                player.send(new GROUP_INFO(group));
                return;
            }
        }
    }
}
