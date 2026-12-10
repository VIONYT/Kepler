package org.alexdev.http.kepler.template;

import io.pebbletemplates.pebble.PebbleEngine;
import io.pebbletemplates.pebble.loader.FileLoader;
import io.pebbletemplates.pebble.template.PebbleTemplate;
import org.alexdev.duckhttpd.response.ResponseBuilder;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.duckhttpd.util.config.Settings;
import org.alexdev.http.kepler.template.binders.AlertBinder;
import org.alexdev.http.kepler.template.binders.SessionBinder;
import org.alexdev.http.kepler.template.binders.SiteBinder;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.log.Log;
import org.alexdev.kepler.util.config.ServerConfiguration;

import java.io.StringWriter;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Pebble template (the name is kept from upstream). Auto-escaping is ON: every {{ value }} is HTML-escaped, use
 * {{ value | raw }} only for HTML the server built or sanitized itself (e.g. BBCode.format output).
 */
public class TwigTemplate extends Template {
    private static PebbleEngine engine;

    private PebbleTemplate compiledTemplate;
    private final Map<String, Object> context = new HashMap<>();

    public TwigTemplate(WebConnection webConnection) {
        super(webConnection);
    }

    private static synchronized PebbleEngine getEngine() {
        if (engine == null) {
            FileLoader loader = new FileLoader();
            loader.setPrefix(Path.of(ServerConfiguration.getString("template.directory"), ServerConfiguration.getString("template.name")).toAbsolutePath().toString());

            // No template cache: edited templates are picked up without a restart
            engine = new PebbleEngine.Builder()
                    .loader(loader)
                    .strictVariables(false)
                    .cacheActive(false)
                    .extension(new PresentTest())
                    .build();
        }

        return engine;
    }

    @Override
    public void start(String view) {
        try {
            this.compiledTemplate = getEngine().getTemplate(view + ".tpl");
        } catch (Exception ex) {
            Log.getErrorLogger().error("Could not load template " + view + ": ", ex);
        }

        if (this.webConnection != null && this.webConnection.session().getBoolean(SessionUtil.LOGGED_IN)) {
            var playerDetails = PlayerDao.getDetails(this.webConnection.session().getInt(SessionUtil.USER_ID));

            if (playerDetails == null) {
                SessionUtil.logout(this.webConnection); // account was deleted
            } else {
                this.set("playerDetails", playerDetails);
            }
        }
    }

    @Override
    public void set(String name, Object value) {
        this.context.put(name, value);
    }

    @Override
    public Object get(String name) {
        return this.context.get(name);
    }

    /**
     * Render the template to a string.
     *
     * @return the html
     * @throws Exception if the template is missing or fails to evaluate
     */
    public String renderHTML() throws Exception {
        this.registerBinder(new SessionBinder());
        this.registerBinder(new SiteBinder());

        if (this.webConnection != null) {
            this.registerBinder(new AlertBinder(this.webConnection.session().getString("alertMessage")));
        }

        StringWriter writer = new StringWriter();
        this.compiledTemplate.evaluate(writer, this.context);
        return writer.toString();
    }

    @Override
    public void render() {
        try {
            var response = ResponseBuilder.create(this.renderHTML());

            for (var entry : this.webConnection.headers().entrySet()) {
                response.headers().add(entry.getKey(), entry.getValue());
            }

            this.webConnection.send(response);
            this.webConnection.headers().clear();
        } catch (Exception ex) {
            this.webConnection.send(Settings.getInstance().getDefaultResponses().getErrorResponse(this.webConnection, ex));
        }
    }
}
