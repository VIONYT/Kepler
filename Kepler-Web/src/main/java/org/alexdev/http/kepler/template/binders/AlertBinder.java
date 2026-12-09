package org.alexdev.http.kepler.template.binders;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.duckhttpd.template.TemplateBinder;

/**
 * {{ alert.hasAlert }} / {{ alert.message }}: one-time message from the session key alertMessage.
 */
public class AlertBinder implements TemplateBinder {
    private final String message;

    public AlertBinder(String message) {
        this.message = message;
    }

    @Override
    public void onRegister(Template template, WebConnection webConnection) {
        template.set("alert", this);
    }

    public boolean isHasAlert() {
        return message != null && !message.isEmpty();
    }

    public String getMessage() {
        return message;
    }
}
