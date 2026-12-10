package org.alexdev.http.kepler.controllers.housekeeping;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.util.RconUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.http.kepler.util.config.WebSettingsConfigWriter;
import org.alexdev.kepler.dao.mysql.SettingsDao;
import org.alexdev.kepler.server.rcon.messages.RconHeader;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.alexdev.http.kepler.controllers.housekeeping.HousekeepingController.*;

/**
 * Edit the settings table (only existing keys). The website reloads it at once, the game server via RCON reload_settings
 * (same as ":reload settings").
 */
public class HousekeepingConfigController {
    public static void configurations(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/configurations", "configuration");

        if (template == null) {
            return;
        }

        Map<String, String> settings = new TreeMap<>(SettingsDao.getAllSettings());

        if (SessionUtil.isPost(webConnection)) {
            StringBuilder changed = new StringBuilder();

            for (var setting : settings.entrySet()) {
                String value = SessionUtil.getRawPost(webConnection, setting.getKey());
                // Value the form was rendered with: a key the admin did not edit is skipped, so a stale page never
                // reverts what someone else (HK, :setconfig, the game itself) changed since then
                List<String> original = postAll(webConnection, "orig:" + setting.getKey());

                if (postAll(webConnection, setting.getKey()).isEmpty() || value.equals(setting.getValue()) || value.length() > 65535
                        || (!original.isEmpty() && value.equals(original.get(0)))) {
                    continue;
                }

                SettingsDao.updateSetting(setting.getKey(), value);
                changed.append(setting.getKey()).append(": ").append(setting.getValue()).append(" -> ").append(value).append("; ");
            }

            if (!changed.isEmpty()) {
                GameConfiguration.getInstance(new WebSettingsConfigWriter());
                RconUtil.sendCommand(RconHeader.RELOAD_SETTINGS, Map.of());
                log(template, "housekeeping", -1, "Changed settings", changed.toString());
            }

            alert(webConnection, "success", "The configuration has been saved and reloaded on the website and the game server.");
            webConnection.redirect(PATH + "/configurations");
            return;
        }

        template.set("configs", settings);
        render(webConnection, template, "Configurations");
    }
}
