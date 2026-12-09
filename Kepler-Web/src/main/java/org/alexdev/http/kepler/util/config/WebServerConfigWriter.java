package org.alexdev.http.kepler.util.config;

import org.alexdev.kepler.util.config.writer.ConfigWriter;

import java.io.PrintWriter;
import java.util.HashMap;
import java.util.Map;

/**
 * Writes webserver-config.ini. Every key can be overridden by an environment variable ("mysql.user" -> MYSQL_USER).
 */
public class WebServerConfigWriter implements ConfigWriter {
    @Override
    public Map<String, String> setConfigurationDefaults() {
        Map<String, String> config = new HashMap<>();
        config.put("site.directory", "tools/www");

        config.put("bind.ip", "127.0.0.1");
        config.put("bind.port", "8080");
        config.put("trusted.proxies", "");

        config.put("rcon.ip", "127.0.0.1");
        config.put("rcon.port", "12309");

        // Same keys and defaults as the game server (server.ini), Storage reads them
        config.put("mysql.hostname", "127.0.0.1");
        config.put("mysql.port", "3306");
        config.put("mysql.user", "kepler");
        config.put("mysql.password", "verysecret");
        config.put("mysql.database", "kepler");

        config.put("template.directory", "tools/www-tpl");
        config.put("template.name", "default-en");

        config.put("page.encoding", "utf-8");
        return config;
    }

    @Override
    public void setConfigurationData(Map<String, String> config, PrintWriter writer) {
        writer.println("[Site]");
        writer.println("site.directory=" + config.get("site.directory"));
        writer.println("");
        writer.println("[Global]");
        writer.println("bind.ip=" + config.get("bind.ip"));
        writer.println("bind.port=" + config.get("bind.port"));
        writer.println("# Comma separated IPs of reverse proxies whose X-Real-IP/X-Forwarded-For header is the client IP");
        writer.println("trusted.proxies=" + config.get("trusted.proxies"));
        writer.println("");
        writer.println("[Rcon]");
        writer.println("rcon.ip=" + config.get("rcon.ip"));
        writer.println("rcon.port=" + config.get("rcon.port"));
        writer.println("");
        writer.println("[Database]");
        writer.println("mysql.hostname=" + config.get("mysql.hostname"));
        writer.println("mysql.port=" + config.get("mysql.port"));
        writer.println("mysql.user=" + config.get("mysql.user"));
        writer.println("mysql.password=" + config.get("mysql.password"));
        writer.println("mysql.database=" + config.get("mysql.database"));
        writer.println("");
        writer.println("[Template]");
        writer.println("template.directory=" + config.get("template.directory"));
        writer.println("template.name=" + config.get("template.name"));
        writer.println("page.encoding=" + config.get("page.encoding"));
        writer.flush();
        writer.close();
    }
}
