package org.alexdev.kepler.messages.incoming.handshake;

import org.alexdev.kepler.dao.mysql.LoginAttemptDao;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.messages.outgoing.user.LOCALISED_ERROR;
import org.alexdev.kepler.messages.types.MessageEvent;
import org.alexdev.kepler.server.netty.NettyPlayerNetwork;
import org.alexdev.kepler.server.netty.streams.NettyRequest;
import org.alexdev.kepler.util.StringUtil;

public class TRY_LOGIN implements MessageEvent {

    @Override
    public void handle(Player player, NettyRequest reader) {
        if (player.isLoggedIn()) {
            return;
        }
        
        String username = StringUtil.filterInput(reader.readString(), true);
        String password = StringUtil.filterInput(reader.readString(), true);

        // same throttle as the website (same credential); the v14 client only knows "Login incorrect"
        int userId = PlayerDao.getId(username);
        String ip = NettyPlayerNetwork.getIpAddress(player.getNetwork().getChannel());

        // unknown name: no password check at all, so no attempt can skip the throttle (like the website)
        if (userId <= 0 || !LoginAttemptDao.reserveAttempt(userId, ip)) {
            player.send(new LOCALISED_ERROR("Login incorrect"));
            return;
        }

        if (!PlayerDao.login(player.getDetails(), username, password)) {
            player.send(new LOCALISED_ERROR("Login incorrect"));
        } else {
            LoginAttemptDao.clearAttempts(userId, ip);
            player.login();
        }
    }
}
