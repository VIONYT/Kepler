package org.alexdev.kepler.messages.incoming.welcomingparty;

import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.messages.types.MessageEvent;
import org.alexdev.kepler.server.netty.streams.NettyRequest;
import org.apache.commons.lang3.math.NumberUtils;

public class REJECT_TUTOR_INVITATION implements MessageEvent {
    @Override
    public void handle(Player player, NettyRequest reader) {
        // The client sends the user ID as string, god knows why
        player.getGuideManager().getInvites().remove(NumberUtils.toInt(reader.readString()));
    }
}
