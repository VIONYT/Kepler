package org.alexdev.kepler.messages.incoming.welcomingparty;

import org.alexdev.kepler.game.guides.GuideManager;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.player.PlayerManager;
import org.alexdev.kepler.game.room.Room;
import org.alexdev.kepler.messages.outgoing.welcomingparty.INVITATION_FOLLOW_FAILED;
import org.alexdev.kepler.messages.types.MessageEvent;
import org.alexdev.kepler.server.netty.streams.NettyRequest;
import org.apache.commons.lang3.math.NumberUtils;

public class ACCEPT_TUTOR_INVITATION implements MessageEvent {
    @Override
    public void handle(Player player, NettyRequest reader) {
        // The client sends the user ID as string, god knows why
        int userId = NumberUtils.toInt(reader.readString());

        if (!player.getGuideManager().getInvites().remove(userId)) {
            player.send(new INVITATION_FOLLOW_FAILED());
            return;
        }

        Player newb = PlayerManager.getInstance().getPlayerById(userId);
        Room room = newb != null ? newb.getRoomUser().getRoom() : null;

        // Only the first guide gets the newbie, who must still be in their own room
        if (room == null || !room.isOwner(userId) || !GuideManager.getInstance().cancelInvitation(newb)) {
            player.send(new INVITATION_FOLLOW_FAILED());
            return;
        }

        GuideManager.getInstance().guideFound(player, newb);

        if (player.getRoomUser().getRoom() != room) {
            player.getRoomUser().setAuthenticateId(room.getId());
            room.forward(player, false);
        }
    }
}
