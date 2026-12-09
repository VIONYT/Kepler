package org.alexdev.http.kepler.util.config;

import org.alexdev.kepler.dao.mysql.SettingsDao;
import org.alexdev.kepler.util.config.writer.ConfigWriter;
import org.alexdev.kepler.util.config.writer.GameConfigWriter;

import java.io.PrintWriter;
import java.util.Map;

/**
 * Defaults for the CMS keys in the DB table settings (inserted when missing), plus all game server keys.
 */
public class WebSettingsConfigWriter implements ConfigWriter {
    @Override
    public Map<String, String> setConfigurationDefaults() {
        Map<String, String> config = new GameConfigWriter().setConfigurationDefaults();
        config.put("site.name", "Habbo");
        config.put("site.path", "http://localhost:8080");
        config.put("static.content.path", "http://localhost:8080");

        // Check the RCON port to show the hotel as online/offline
        config.put("hotel.check.online", "true");
        config.put("maintenance", "false");

        // v14 Shockwave loader (paths of the Kepler-www gamedata package)
        config.put("loader.game.ip", "127.0.0.1");
        config.put("loader.game.port", "12321");
        config.put("loader.mus.ip", "127.0.0.1");
        config.put("loader.mus.port", "12322");
        config.put("loader.dcr", "http://localhost/dcr/14.1_b8/habbo.dcr");
        config.put("loader.external.variables", "http://localhost/gamedata/external_variables.txt");
        config.put("loader.external.texts", "http://localhost/gamedata/external_texts.txt");

        // Registration (/register): v14 figures (25 digits) for the boy/girl choice, changed later in the hotel
        config.put("registration.disabled", "false");
        config.put("registration.captcha", "true");
        config.put("registration.figure.male", "1000118001270012900121001");
        config.put("registration.figure.female", "5150160001700017250163001");

        // Groups (price in credits) and their discussion forums (topics/replies per page)
        config.put("group.purchase.cost", "20");
        config.put("discussions.per.page", "10");
        config.put("discussions.replies.per.page", "10");

        // Housekeeping (/allseeingeye/hk): minimum rank to log in (6 = moderator)
        config.put("housekeeping.min.rank", "6");
        return config;
    }

    /**
     * Writes CMS settings given as environment variables (site.path -> SITE_PATH, same rule as the ini files) into the
     * settings table, so Docker can set them. Game server keys are skipped. Call after the rows exist.
     */
    public static void applyEnvironment() {
        Map<String, String> gameKeys = new GameConfigWriter().setConfigurationDefaults();

        for (String key : new WebSettingsConfigWriter().setConfigurationDefaults().keySet()) {
            String value = System.getenv(key.replace('.', '_').toUpperCase());

            if (!gameKeys.containsKey(key) && value != null && !value.isEmpty()) {
                SettingsDao.updateSetting(key, value);
            }
        }
    }

    @Override
    public void setConfigurationData(Map<String, String> config, PrintWriter writer) {

    }
}
