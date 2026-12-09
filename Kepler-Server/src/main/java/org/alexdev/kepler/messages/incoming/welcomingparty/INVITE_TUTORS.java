package org.alexdev.kepler.messages.incoming.welcomingparty;

import org.alexdev.kepler.game.guides.GuideManager;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.room.Room;
import org.alexdev.kepler.messages.outgoing.welcomingparty.INVITATION_EXISTS;
import org.alexdev.kepler.messages.outgoing.welcomingparty.INVITATION_EXPIRED;
import org.alexdev.kepler.messages.types.MessageEvent;
import org.alexdev.kepler.server.netty.streams.NettyRequest;

public class INVITE_TUTORS implements MessageEvent {
    @Override
    public void handle(Player player, NettyRequest reader) {
        Room room = player.getRoomUser().getRoom();

        // Guides are invited to the newbie's own room
        if (room == null || !room.isOwner(player.getDetails().getId()) || !GuideManager.getInstance().isGuidable(player)) {
            return;
        }

        if (player.getGuideManager().getWaitingSince().get() > 0) {
            player.send(new INVITATION_EXISTS());
            return;
        }

        if (!GuideManager.getInstance().invite(player)) {
            player.send(new INVITATION_EXPIRED());
        }
    }
}
