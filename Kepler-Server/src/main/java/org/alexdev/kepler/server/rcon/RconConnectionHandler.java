package org.alexdev.kepler.server.rcon;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import org.alexdev.kepler.Kepler;
import org.alexdev.kepler.dao.mysql.CurrencyDao;
import org.alexdev.kepler.game.GameScheduler;
import org.alexdev.kepler.game.ads.AdManager;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.messenger.MessengerUser;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.player.PlayerManager;
import org.alexdev.kepler.game.room.RoomManager;
import org.alexdev.kepler.log.Log;
import org.alexdev.kepler.messages.outgoing.messenger.REMOVE_FRIEND;
import org.alexdev.kepler.messages.outgoing.moderation.USER_BANNED;
import org.alexdev.kepler.messages.outgoing.user.ALERT;
import org.alexdev.kepler.messages.outgoing.user.currencies.CREDIT_BALANCE;
import org.alexdev.kepler.server.rcon.messages.RconMessage;
import org.alexdev.kepler.util.config.GameConfiguration;
import org.alexdev.kepler.util.config.writer.GameConfigWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class RconConnectionHandler extends ChannelInboundHandlerAdapter {
    final private static Logger log = LoggerFactory.getLogger(RconConnectionHandler.class);

    private final RconServer server;

    public RconConnectionHandler(RconServer rconServer) {
        this.server = rconServer;
    }

    @Override
    public void channelRegistered(ChannelHandlerContext ctx) {
        if (!this.server.getChannels().add(ctx.channel()) || Kepler.isShuttingdown()) {
            //Log.getErrorLogger().error("Could not accept RCON connection from {}", ctx.channel().remoteAddress().toString().replace("/", "").split(":")[0]);
            ctx.close();
        }

        //log.info("[RCON] Connection from {}", ctx.channel().remoteAddress().toString().replace("/", "").split(":")[0]);
    }

    @Override
    public void channelUnregistered(ChannelHandlerContext ctx) {
        this.server.getChannels().remove(ctx.channel());
        //log.info("[RCON] Disconnection from {}", ctx.channel().remoteAddress().toString().replace("/", "").split(":")[0]);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof RconMessage)) {
            return;
        }

        RconMessage message = (RconMessage) msg;
        //log.info("[RCON] Message received: " + message.getHeader());

        try {
            switch (message.getHeader()) {
                case REFRESH_LOOKS:
                    Player online = PlayerManager.getInstance().getPlayerById(Integer.parseInt(message.getValues().get("userId")));

                    if (online != null) {
                        online.getRoomUser().refreshAppearance();
                    }

                    break;
                case HOTEL_ALERT:
                    String hotelAlert = message.getValues().get("message");

                    StringBuilder alert = new StringBuilder();
                    alert.append(hotelAlert);

                    if (message.getValues().containsKey("sender")) {
                    String messageSender = message.getValues().get("sender");
                    alert.append("<br>");
                    alert.append("<br>");
                    alert.append("- ").append(messageSender);
}
                    for (Player player : PlayerManager.getInstance().getPlayers()) {
                        player.send(new ALERT(alert.toString()));
                    }
                    break;
                case REFRESH_CLUB:
                    online = PlayerManager.getInstance().getPlayerById(Integer.parseInt(message.getValues().get("userId")));

                    if (online != null) {
                        PlayerDetails playerDetails = PlayerDao.getDetails(online.getDetails().getId());

                        online.getDetails().setCredits(playerDetails.getCredits());
                        online.getDetails().setClubExpiration(playerDetails.getClubExpiration());
                        online.getDetails().setFirstClubSubscription(playerDetails.getFirstClubSubscription());

                        online.send(new CREDIT_BALANCE(online.getDetails()));
                        online.refreshFuserights();
                        online.refreshClub();
                    }

                    break;
                case REFRESH_HAND:
                    online = PlayerManager.getInstance().getPlayerById(Integer.parseInt(message.getValues().get("userId")));

                    if (online != null) {
                        online.getInventory().reload();

                        if (online.getRoomUser().getRoom() != null)
                            online.getInventory().getView("new");
                    }

                    break;
                case REFRESH_CREDITS:
                    online = PlayerManager.getInstance().getPlayerById(Integer.parseInt(message.getValues().get("userId")));

                    if (online != null) {
                        online.getDetails().setCredits(CurrencyDao.getCredits(online.getDetails().getId()));
                        online.send(new CREDIT_BALANCE(online.getDetails()));
                    }

                    break;
                case DISCONNECT_USER:
                    // Website (housekeeping) banned the user or changed their rank: log them out of the hotel
                    online = PlayerManager.getInstance().getPlayerById(Integer.parseInt(message.getValues().get("userId")));

                    if (online != null) {
                        var ban = online.getDetails().isBanned();

                        if (ban != null) {
                            online.send(new USER_BANNED(ban.getKey()));
                            GameScheduler.getInstance().getService().schedule(online::kickFromServer, 1, TimeUnit.SECONDS);
                        } else {
                            online.kickFromServer();
                        }
                    }

                    break;
                case REMOVE_FRIEND:
                    // Website removed the friendship (both rows are already deleted): update the consoles of online users
                    int userId = Integer.parseInt(message.getValues().get("userId"));
                    int friendId = Integer.parseInt(message.getValues().get("friendId"));

                    for (int[] pair : new int[][] { { userId, friendId }, { friendId, userId } }) {
                        online = PlayerManager.getInstance().getPlayerById(pair[0]);

                        if (online == null || !online.getMessenger().hasFriend(pair[1])) {
                            continue;
                        }

                        MessengerUser removed = online.getMessenger().getFriend(pair[1]);
                        online.getMessenger().removeFriend(pair[1]);
                        online.send(new REMOVE_FRIEND(removed));
                    }

                    break;
                case FRIEND_REQUEST:
                    // Website stored a friend request from userId to friendId: show it in the online console
                    online = PlayerManager.getInstance().getPlayerById(Integer.parseInt(message.getValues().get("friendId")));

                    if (online != null) {
                        PlayerDetails requester = PlayerDao.getDetails(Integer.parseInt(message.getValues().get("userId")));

                        if (requester != null) {
                            online.getMessenger().receiveRequest(new MessengerUser(requester));
                        }
                    }

                    break;
                case REFRESH_SETTINGS:
                    // Account settings changed on the website: reload the cached preferences of an online user
                    online = PlayerManager.getInstance().getPlayerById(Integer.parseInt(message.getValues().get("userId")));

                    if (online != null) {
                        PlayerDetails newDetails = PlayerDao.getDetails(online.getDetails().getId());

                        if (newDetails != null) {
                            boolean wasVisible = online.getDetails().isOnlineStatusVisible();

                            online.getDetails().setAllowStalking(newDetails.doesAllowStalking());
                            online.getDetails().setAllowFriendRequests(newDetails.isAllowFriendRequests());
                            online.getDetails().setWordFilterEnabled(newDetails.isWordFilterEnabled());
                            online.getDetails().setOnlineStatusVisible(newDetails.isOnlineStatusVisible());

                            if (wasVisible != newDetails.isOnlineStatusVisible()) {
                                online.getMessenger().sendStatusUpdate();
                            }
                        }
                    }

                    break;
                case REFRESH_ADS:
                    AdManager.reset();
                    break;
                case RELOAD_SETTINGS:
                    // Same as ":reload settings" (settings changed in the housekeeping)
                    GameConfiguration.reset(new GameConfigWriter());
                    break;
                case REFRESH_ROOM_BADGES:
                    RoomManager.getInstance().reloadBadges();
                    RoomManager.getInstance().giveBadges();
                    break;
                case REFRESH_GROUP_PERMS:
                    // Membership, rank or favourite group of a user changed on the website
                    online = PlayerManager.getInstance().getPlayerById(Integer.parseInt(message.getValues().get("userId")));

                    if (online != null) {
                        PlayerDetails newDetails = PlayerDao.getDetails(online.getDetails().getId());

                        if (newDetails != null) {
                            online.getDetails().setFavouriteGroupId(newDetails.getFavouriteGroupId());
                        }

                        online.refreshJoinedGroups();
                        online.sendFavouriteGroup();
                    }

                    break;
                case REFRESH_GROUP:
                case GROUP_DELETED:
                    int groupId = Integer.parseInt(message.getValues().get("groupId"));

                    for (Player player : PlayerManager.getInstance().getPlayers()) {
                        if (player.getJoinedGroup(groupId) == null) {
                            continue;
                        }

                        player.refreshJoinedGroups();

                        if (player.getDetails().getFavouriteGroupId() == groupId) {
                            player.sendFavouriteGroup();
                        }
                    }

                    break;
            }
        } catch (Exception ex) {
            Log.getErrorLogger().error("[RCON] Error occurred when handling RCON message: ", ex);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        if (cause instanceof Exception) {
            if (!(cause instanceof IOException)) {
                Log.getErrorLogger().error("[RCON] Error occurred: ", cause);
            }
        }

        ctx.close();
    }
}
