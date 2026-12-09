package org.alexdev.kepler.messages.incoming.rooms;

import org.alexdev.kepler.game.ads.AdManager;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.room.Room;
import org.alexdev.kepler.messages.outgoing.rooms.ROOM_AD;
import org.alexdev.kepler.messages.types.MessageEvent;
import org.alexdev.kepler.server.netty.streams.NettyRequest;

public class GETROOMAD implements MessageEvent {
    @Override
    public void handle(Player player, NettyRequest reader) {
        Room room = player.getRoomUser().getRoom();
        player.send(new ROOM_AD(room == null ? null : AdManager.getInstance().getRandomAd(room.getId())));
    }
}
