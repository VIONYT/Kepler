package org.alexdev.http.kepler.util;

import org.alexdev.kepler.log.Log;
import org.alexdev.kepler.server.rcon.messages.RconHeader;
import org.alexdev.kepler.util.StringUtil;
import org.alexdev.kepler.util.config.ServerConfiguration;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Map;

/**
 * Sends RCON messages to the game server (headers: {@link RconHeader}, format: RconNetworkDecoder).
 */
public class RconUtil {
    /**
     * Send a command in the background; if the game server cannot be reached the error is logged.
     *
     * @param header the command
     * @param parameters the parameters, e.g. userId
     */
    public static void sendCommand(RconHeader header, Map<String, Object> parameters) {
        Thread.startVirtualThread(() -> {
            try {
                send(header, parameters);
            } catch (IOException e) {
                Log.getErrorLogger().error("Could not send RCON command " + header.getRawHeader() + ": " + e.getMessage());
            }
        });
    }

    private static void send(RconHeader header, Map<String, Object> parameters) throws IOException {
        ByteArrayOutputStream message = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(message);

        writeString(data, header.getRawHeader());
        data.writeInt(parameters.size());

        for (var entry : parameters.entrySet()) {
            writeString(data, entry.getKey());
            writeString(data, String.valueOf(entry.getValue()));
        }

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(ServerConfiguration.getString("rcon.ip"), ServerConfiguration.getInteger("rcon.port")), 5000);
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            out.writeInt(message.size());
            message.writeTo(out);
            out.flush();
        }
    }

    private static void writeString(DataOutputStream data, String value) throws IOException {
        byte[] bytes = value.getBytes(StringUtil.getCharset());
        data.writeInt(bytes.length);
        data.write(bytes);
    }
}
