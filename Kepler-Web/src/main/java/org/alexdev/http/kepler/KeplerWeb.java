package org.alexdev.http.kepler;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import org.alexdev.duckhttpd.routes.RouteManager;
import org.alexdev.duckhttpd.server.WebChannelInitializer;
import org.alexdev.duckhttpd.session.CookieSessionManager;
import org.alexdev.duckhttpd.util.config.Settings;
import org.alexdev.http.kepler.server.ServerResponses;
import org.alexdev.http.kepler.game.stickers.StickerManager;
import org.alexdev.http.kepler.server.Watchdog;
import org.alexdev.http.kepler.template.TwigTemplate;
import org.alexdev.http.kepler.util.config.WebLoggingConfiguration;
import org.alexdev.http.kepler.util.config.WebServerConfigWriter;
import org.alexdev.http.kepler.util.config.WebSettingsConfigWriter;
import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.util.config.GameConfiguration;
import org.alexdev.kepler.util.config.ServerConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class KeplerWeb {
    private static final Logger log = LoggerFactory.getLogger(KeplerWeb.class);

    /**
     * Starts the Kepler CMS: config, database, settings, routes, then the HTTP server.
     */
    public static void main(String[] args) throws Exception {
        WebLoggingConfiguration.checkLoggingConfig();
        ServerConfiguration.setWriter(new WebServerConfigWriter());
        ServerConfiguration.load("webserver-config.ini");

        log.info("Kepler-Web (CMS for the v14 client)");

        Settings settings = Settings.getInstance();
        settings.setSiteDirectory(ServerConfiguration.getString("site.directory"));
        settings.setDefaultResponses(new ServerResponses());
        settings.setTemplateBase(TwigTemplate.class);
        settings.setSaveSessions(true);
        settings.setPageEncoding(ServerConfiguration.getString("page.encoding"));

        if (!Storage.connect()) {
            return;
        }

        GameConfiguration.getInstance(new WebSettingsConfigWriter());
        WebSettingsConfigWriter.applyEnvironment();
        GameConfiguration.getInstance(new WebSettingsConfigWriter());
        StickerManager.reload();

        Executors.newSingleThreadScheduledExecutor().scheduleWithFixedDelay(new Watchdog(), 0, 30, TimeUnit.SECONDS);

        Routes.register();
        log.info("Registered {} route(s)", RouteManager.getRoutes().size());

        String ip = ServerConfiguration.getString("bind.ip");
        int port = ServerConfiguration.getInteger("bind.port");

        // Own bootstrap instead of duckHTTPD's WebServer, which ignores the bind address
        CookieSessionManager.getInstance();
        new ServerBootstrap()
                .group(new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory()))
                .channel(NioServerSocketChannel.class)
                .childHandler(new WebChannelInitializer())
                .bind(ip, port).sync();

        log.info("Web server is listening on {}:{}", ip, port);
    }
}
