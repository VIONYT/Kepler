package org.alexdev.http.kepler.server;

import org.alexdev.http.kepler.dao.CommunityDao;
import org.alexdev.http.kepler.dao.NewsDao;
import org.alexdev.http.kepler.dao.SiteDao;
import org.alexdev.http.kepler.game.news.NewsManager;
import org.alexdev.http.kepler.game.stickers.StickerManager;
import org.alexdev.http.kepler.util.config.WebSettingsConfigWriter;
import org.alexdev.kepler.dao.mysql.LoginAttemptDao;
import org.alexdev.kepler.game.wordfilter.WordfilterManager;
import org.alexdev.kepler.log.Log;
import org.alexdev.kepler.util.config.GameConfiguration;
import org.alexdev.kepler.util.config.ServerConfiguration;

import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * Runs every 30 seconds: reloads the settings table and news categories, caches hotel status for the templates and
 * publishes news articles whose publish date has passed, reloads the wordfilter (minimail) and the web store catalogue,
 * deletes expired failed-login counters and orders the hot groups of the community page.
 */
public class Watchdog implements Runnable {
    public static volatile boolean IS_SERVER_ONLINE;
    public static volatile int USERS_ONLINE;
    public static volatile int LAST_VISITS;

    @Override
    public void run() {
        try {
            GameConfiguration.getInstance(new WebSettingsConfigWriter());

            IS_SERVER_ONLINE = !GameConfiguration.getInstance().getBoolean("hotel.check.online") ||
                    isHostOnline(ServerConfiguration.getString("rcon.ip"), ServerConfiguration.getInteger("rcon.port"));
            USERS_ONLINE = IS_SERVER_ONLINE ? GameConfiguration.getInstance().getInteger("players.online") : 0;
            LAST_VISITS = SiteDao.getLastVisits();

            NewsDao.publishFutureArticles();
            NewsManager.reload();
            StickerManager.reload();
            WordfilterManager.reset(); // pick up words changed in the DB or by the game server's :reload wordfilter
            LoginAttemptDao.deleteExpired();
            CommunityDao.refreshHotGroups();
        } catch (Exception ex) {
            Log.getErrorLogger().error("Watchdog error: ", ex);
        }
    }

    private static boolean isHostOnline(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 2000);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }
}
