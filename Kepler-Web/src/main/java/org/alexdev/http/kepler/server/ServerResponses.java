package org.alexdev.http.kepler.server;

import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpResponseStatus;
import org.alexdev.duckhttpd.exceptions.NoServerResponseException;
import org.alexdev.duckhttpd.response.ResponseBuilder;
import org.alexdev.duckhttpd.response.WebResponses;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.template.TwigTemplate;
import org.alexdev.kepler.log.Log;

public class ServerResponses implements WebResponses {
    @Override
    public FullHttpResponse getErrorResponse(WebConnection client, Throwable throwable) {
        if (throwable instanceof NoServerResponseException) {
            Log.getErrorLogger().error("Server did not send response for: " + (client == null ? "?" : client.getRouteRequest()));
        } else if (throwable != null) {
            Log.getErrorLogger().error("Error occurred: ", throwable);
        }

        return ResponseBuilder.create(HttpResponseStatus.INTERNAL_SERVER_ERROR, "<html><body><h1>Internal Server Error</h1></body></html>");
    }

    @Override
    public FullHttpResponse getResponse(HttpResponseStatus status, WebConnection webConnection) {
        if (status == HttpResponseStatus.NOT_FOUND) {
            try {
                var template = new TwigTemplate(webConnection);
                template.start("overrides/default");
                return ResponseBuilder.create(HttpResponseStatus.NOT_FOUND, template.renderHTML());
            } catch (Exception e) {
                Log.getErrorLogger().error("Could not render 404 page: ", e);
            }
        }

        return ResponseBuilder.create(status, "<html><body><h1>" + status.reasonPhrase() + "</h1></body></html>");
    }
}
