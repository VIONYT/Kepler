package org.alexdev.http.kepler.controllers.site;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.dao.MinimailDao;
import org.alexdev.http.kepler.game.minimail.MinimailMessage;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.dao.mysql.MessengerDao;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.PlayerDetails;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Minimail habblet on /me (minimail.js): folders inbox/sent/trash, conversations, compose to friends, reply.
 * Every action only touches the logged in user's own message copies (MinimailDao checks target_id).
 */
public class MinimailController {
    public static final int PAGE_SIZE = 10;
    public static final int MAX_RECIPIENTS = 50;
    public static final int MAX_SUBJECT_LENGTH = 100;
    public static final int MAX_BODY_LENGTH = 4096;
    public static final int MAX_SENT_PER_HOUR = 100;

    private static final String LABEL = "minimailLabel";

    /**
     * POST label, start, unreadOnly, conversationId: the message list of a folder.
     */
    public static void loadMessages(WebConnection webConnection) {
        PlayerDetails user = getUser(webConnection);

        if (user == null) {
            return;
        }

        renderMessages(webConnection, user, null);
    }

    /**
     * Fill the message list variables of habblet/minimail/minimail_messages.tpl (also used by /me).
     *
     * @param webConnection the connection
     * @param template the template
     * @param user the logged in user
     */
    public static void appendMessages(WebConnection webConnection, Template template, PlayerDetails user) {
        String label = param(webConnection, "label");

        if (label.isBlank()) {
            label = webConnection.session().getStringOrElse(LABEL, "inbox");

            if ("conversation".equals(label) && intParam(webConnection, "conversationId") == 0) {
                label = "inbox";
            }
        }

        if (!List.of("inbox", "sent", "trash", "conversation").contains(label)) {
            label = "inbox";
        }

        int start = Math.max(0, intParam(webConnection, "start"));
        int conversationId = intParam(webConnection, "conversationId");
        boolean unreadOnly = label.equals("inbox") && Boolean.parseBoolean(param(webConnection, "unreadOnly"));

        webConnection.session().set(LABEL, label);

        int total = MinimailDao.count(user.getId(), label, conversationId, unreadOnly);
        List<MinimailMessage> messages = MinimailDao.getMessages(user.getId(), label, conversationId, unreadOnly, start, PAGE_SIZE);

        if (user.isWordFilterEnabled()) {
            messages.forEach(MinimailMessage::applyWordfilter);
        }

        template.set("minimailLabel", label);
        template.set("unreadOnly", unreadOnly);
        template.set("minimailMessages", messages);
        template.set("totalMessages", total);
        template.set("minimailClient", false);
        template.set("startPage", start + 1);
        template.set("endPage", Math.min(start + PAGE_SIZE, total));
        template.set("showNewer", start > 0);
        template.set("showNewest", start >= 2 * PAGE_SIZE);
        template.set("showOlder", start + PAGE_SIZE < total);
        template.set("showOldest", start + 2 * PAGE_SIZE < total);
    }

    /**
     * Render the message list, with the X-JSON header minimail.js expects (total + optional status message).
     */
    private static void renderMessages(WebConnection webConnection, PlayerDetails user, String message) {
        var template = webConnection.template("habblet/minimail/minimail_messages");
        appendMessages(webConnection, template, user);

        // message is always one of the fixed texts in this class (no user input in the JSON)
        webConnection.headers().put("X-JSON", "{" + (message == null ? "" : "\"message\":\"" + message + "\",") +
                "\"totalMessages\":" + template.get("totalMessages") + "}");
        template.render();
    }

    /**
     * Friends for the recipient autocomplete: {@code [{"id":1,"name":"Alex"}]}.
     */
    public static void recipients(WebConnection webConnection) {
        PlayerDetails user = getUser(webConnection);

        if (user == null) {
            return;
        }

        StringBuilder json = new StringBuilder();

        for (var friend : MessengerDao.getFriends(user.getId()).values()) {
            json.append(json.isEmpty() ? "" : ",").append("{\"id\":").append(friend.getUserId())
                    .append(",\"name\":").append(HtmlUtil.jsonString(friend.getUsername())).append("}");
        }

        webConnection.send("/*-secure-\n[" + json + "]\n */");
    }

    /**
     * POST body: BBCode preview (escaped HTML).
     */
    public static void preview(WebConnection webConnection) {
        PlayerDetails user = getStateChangingUser(webConnection);

        if (user == null) {
            return;
        }

        webConnection.send(MinimailMessage.format(limit(SessionUtil.getRawPost(webConnection, "body"), MAX_BODY_LENGTH)));
    }

    /**
     * POST recipientIds (comma separated friend ids), subject, body: new message. Or POST messageId, body: reply to
     * one of the user's messages. Recipients must be friends (messenger_friends).
     */
    public static void sendMessage(WebConnection webConnection) {
        PlayerDetails user = getStateChangingUser(webConnection);

        if (user == null) {
            return;
        }

        String body = SessionUtil.getRawPost(webConnection, "body");
        String subject = SessionUtil.getRawPost(webConnection, "subject").trim();

        if (body.length() > MAX_BODY_LENGTH) {
            renderMessages(webConnection, user, "Your message is too long.");
            return;
        }

        // flood limit: every recipient counts (deleting does not give the quota back)
        int quota = MAX_SENT_PER_HOUR - MinimailDao.countSentLastHour(user.getId());

        if (quota <= 0) {
            renderMessages(webConnection, user, "You have sent too many messages. Please wait a while.");
            return;
        }

        var friends = MessengerDao.getFriends(user.getId()).keySet();
        int sent = 0;

        if (webConnection.post().contains("recipientIds")) {
            if (subject.length() > MAX_SUBJECT_LENGTH) {
                renderMessages(webConnection, user, "The subject is too long.");
                return;
            }

            Set<Integer> recipients = new LinkedHashSet<>();

            for (String id : webConnection.post().getString("recipientIds").split(",")) {
                try {
                    recipients.add(Integer.parseInt(id.trim()));
                } catch (NumberFormatException ignored) { }
            }

            if (recipients.size() > MAX_RECIPIENTS) {
                renderMessages(webConnection, user, "You can send a message to " + MAX_RECIPIENTS + " friends at most.");
                return;
            }

            if (recipients.size() > quota) {
                renderMessages(webConnection, user, "You have sent too many messages. Please wait a while.");
                return;
            }

            for (int toId : recipients) {
                if (friends.contains(toId) && MinimailDao.send(user.getId(), toId, subject, body, 0)) {
                    sent++;
                }
            }
        } else {
            MinimailMessage original = MinimailDao.getMessage(intParam(webConnection, "messageId"), user.getId());

            if (original != null) {
                // Reply to the other person of the message (also when replying from the "Sent" folder)
                int toId = original.getSenderId() == user.getId() ? original.getToId() : original.getSenderId();
                int conversationId = original.getConversationId() > 0 ? original.getConversationId() : original.getId();
                String replySubject = original.getSubject().startsWith("Re: ") ? original.getSubject() : "Re: " + original.getSubject();

                if (friends.contains(toId) && MinimailDao.send(user.getId(), toId, limit(replySubject, MAX_SUBJECT_LENGTH), body, conversationId)) {
                    MinimailDao.setConversation(original, user.getId(), conversationId);
                    sent++;
                }
            }
        }

        renderMessages(webConnection, user, sent > 0 ? "Message sent successfully." : "The message could not be sent. You can only send messages to your friends.");
    }

    /**
     * GET/POST messageId: show one message of the user; only POST (minimail.js) marks it read.
     */
    public static void loadMessage(WebConnection webConnection) {
        PlayerDetails user = getUser(webConnection);

        if (user == null) {
            return;
        }

        MinimailMessage message = MinimailDao.getMessage(intParam(webConnection, "messageId"), user.getId());

        if (message == null) {
            webConnection.send("");
            return;
        }

        if (SessionUtil.isPost(webConnection) && !message.isRead() && message.getToId() == user.getId()) {
            MinimailDao.setRead(message.getId(), user.getId());
        }

        if (user.isWordFilterEnabled()) {
            message.applyWordfilter();
        }

        var template = webConnection.template("habblet/minimail/minimail_load_message");
        template.set("minimailLabel", webConnection.session().getStringOrElse(LABEL, "inbox"));
        template.set("minimailMessage", message);
        template.render();
    }

    /**
     * POST messageId: move the user's message to the trash, or delete it if it is in the trash already.
     */
    public static void deleteMessage(WebConnection webConnection) {
        PlayerDetails user = getStateChangingUser(webConnection);

        if (user == null) {
            return;
        }

        MinimailMessage message = MinimailDao.getMessage(intParam(webConnection, "messageId"), user.getId());

        if (message == null) {
            webConnection.send("");
            return;
        }

        if (message.isTrash()) {
            MinimailDao.delete(message.getId(), user.getId());
            renderMessages(webConnection, user, "The message has been deleted.");
        } else {
            MinimailDao.setTrash(message.getId(), user.getId(), true);
            renderMessages(webConnection, user, "The message has been moved to the trash. You can undelete it, if you wish.");
        }
    }

    /**
     * POST messageId: move the user's message out of the trash.
     */
    public static void undeleteMessage(WebConnection webConnection) {
        PlayerDetails user = getStateChangingUser(webConnection);

        if (user == null) {
            return;
        }

        MinimailMessage message = MinimailDao.getMessage(intParam(webConnection, "messageId"), user.getId());

        if (message == null) {
            webConnection.send("");
            return;
        }

        MinimailDao.setTrash(message.getId(), user.getId(), false);
        renderMessages(webConnection, user, "Message undeleted.");
    }

    /**
     * POST: delete all messages in the user's trash.
     */
    public static void emptyTrash(WebConnection webConnection) {
        PlayerDetails user = getStateChangingUser(webConnection);

        if (user == null) {
            return;
        }

        MinimailDao.emptyTrash(user.getId());
        renderMessages(webConnection, user, "The trash has been emptied. Good job!");
    }

    /**
     * Unread messages in the inbox (feed on /me).
     */
    public static int countUnread(PlayerDetails user) {
        return MinimailDao.count(user.getId(), "inbox", 0, true);
    }

    /**
     * The logged in, not banned user, or null (an empty response was sent).
     */
    private static PlayerDetails getUser(WebConnection webConnection) {
        PlayerDetails user = webConnection.session().getBoolean(SessionUtil.LOGGED_IN)
                ? PlayerDao.getDetails(webConnection.session().getInt(SessionUtil.USER_ID)) : null;

        if (user == null || user.isBanned() != null) {
            webConnection.send("");
            return null;
        }

        return user;
    }

    private static PlayerDetails getStateChangingUser(WebConnection webConnection) {
        if (!SessionUtil.isPost(webConnection)) {
            webConnection.send("");
            return null;
        }

        return getUser(webConnection);
    }

    private static String param(WebConnection webConnection, String key) {
        return webConnection.post().contains(key) ? webConnection.post().getString(key) : webConnection.get().getString(key);
    }

    private static int intParam(WebConnection webConnection, String key) {
        try {
            return Integer.parseInt(param(webConnection, key).trim());
        } catch (Exception ex) {
            return 0;
        }
    }

    private static String limit(String text, int length) {
        return text.length() > length ? text.substring(0, length) : text;
    }

}
