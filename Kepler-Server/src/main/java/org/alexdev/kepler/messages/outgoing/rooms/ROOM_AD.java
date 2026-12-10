package org.alexdev.kepler.messages.outgoing.rooms;

import org.alexdev.kepler.game.ads.Advertisement;
import org.alexdev.kepler.messages.types.MessageComposer;
import org.alexdev.kepler.server.netty.streams.NettyResponse;

public class ROOM_AD extends MessageComposer {
    private final Advertisement ad;

    public ROOM_AD(Advertisement ad) {
        this.ad = ad;
    }

    @Override
    public void compose(NettyResponse response) {
        if (this.ad == null) {
            response.writeInt(0); // no ad
            return;
        }

        // v14 reads the raw body as "<image url><TAB><click url>"
        response.write(this.ad.getImage() + "\t" + (this.ad.getUrl() == null ? "" : this.ad.getUrl()));
    }

    @Override
    public short getHeader() {
        return 208; // "CP"
    }
}
