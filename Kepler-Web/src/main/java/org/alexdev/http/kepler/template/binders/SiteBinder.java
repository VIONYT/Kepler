package org.alexdev.http.kepler.template.binders;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.duckhttpd.template.TemplateBinder;
import org.alexdev.http.kepler.Routes;
import org.alexdev.http.kepler.server.Watchdog;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * {{ site.* }}: settings of the DB table settings and the hotel status cached by the Watchdog;
 * {{ gameConfig.getString('key') }} for any other setting.
 */
public class SiteBinder implements TemplateBinder {
    private GameConfiguration config;

    @Override
    public void onRegister(Template template, WebConnection webConnection) {
        this.config = GameConfiguration.getInstance();
        template.set("site", this);
        template.set("gameConfig", this.config);
    }

    public String getSiteName() {
        return config.getString("site.name");
    }

    public String getSitePath() {
        return config.getString("site.path");
    }

    public String getStaticContentPath() {
        return config.getString("static.content.path");
    }

    public String getLoaderGameIp() {
        return config.getString("loader.game.ip");
    }

    public String getLoaderGamePort() {
        return config.getString("loader.game.port");
    }

    public String getLoaderMusIp() {
        return config.getString("loader.mus.ip");
    }

    public String getLoaderMusPort() {
        return config.getString("loader.mus.port");
    }

    public String getLoaderDcr() {
        return config.getString("loader.dcr");
    }

    public String getLoaderVariables() {
        return config.getString("loader.external.variables");
    }

    public String getLoaderTexts() {
        return config.getString("loader.external.texts");
    }

    public boolean isServerOnline() {
        return Watchdog.IS_SERVER_ONLINE;
    }

    public int getUsersOnline() {
        return Watchdog.USERS_ONLINE;
    }

    public String getFormattedUsersOnline() {
        return NumberFormat.getNumberInstance(Locale.US).format(Watchdog.USERS_ONLINE);
    }

    public int getVisits() {
        return Watchdog.LAST_VISITS;
    }

    public String getHousekeepingPath() {
        return Routes.HOUSEKEEPING_PATH;
    }
}
