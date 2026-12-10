package org.alexdev.kepler.messages.incoming.welcomingparty;

import org.alexdev.kepler.game.guides.GuideManager;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.messages.outgoing.welcomingparty.TUTORS_AVAILABLE;
import org.alexdev.kepler.messages.types.MessageEvent;
import org.alexdev.kepler.server.netty.streams.NettyRequest;

public class GET_TUTORS_AVAILABLE implements MessageEvent {
    @Override
    public void handle(Player player, NettyRequest reader) {
        player.send(new TUTORS_AVAILABLE(GuideManager.getInstance().isGuidable(player) &&
                !GuideManager.getInstance().getGuidesAvailable(player).isEmpty()));
    }
}
