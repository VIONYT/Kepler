package org.alexdev.http.kepler.game.minimail;

import org.alexdev.http.kepler.util.BBCode;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.kepler.game.wordfilter.WordfilterManager;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * One copy of a minimail message (table cms_minimail), owned by targetId.
 */
public class MinimailMessage {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter ISO_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ");

    private final int id;
    private final int targetId;
    private final int senderId;
    private final int toId;
    private final boolean isRead;
    private String subject;
    private String message;
    private final LocalDateTime dateSent;
    private final int conversationId;
    private final boolean isTrash;
    private final String senderName;
    private final String senderFigure;
    private final String toName;

    public MinimailMessage(int id, int targetId, int senderId, int toId, boolean isRead, String subject, String message,
                           LocalDateTime dateSent, int conversationId, boolean isTrash, String senderName, String senderFigure, String toName) {
        this.id = id;
        this.targetId = targetId;
        this.senderId = senderId;
        this.toId = toId;
        this.isRead = isRead;
        this.subject = subject;
        this.message = message;
        this.dateSent = dateSent;
        this.conversationId = conversationId;
        this.isTrash = isTrash;
        this.senderName = senderName == null ? "" : senderName;
        this.senderFigure = senderFigure == null ? "" : senderFigure;
        this.toName = toName == null ? "" : toName;
    }

    /**
     * Apply the wordfilter to subject and body (for a reader with users.wordfilter_enabled = 1).
     */
    public void applyWordfilter() {
        this.subject = WordfilterManager.filterSentence(this.subject);
        this.message = WordfilterManager.filterSentence(this.message);
    }

    /**
     * Body as safe HTML: escaped, then BBCode without images. Print with {@code | raw}.
     */
    public String getFormattedMessage() {
        return format(this.message);
    }

    /**
     * BBCode preview/body formatting shared with the compose preview.
     *
     * @param text the user text
     * @return safe HTML
     */
    public static String format(String text) {
        return BBCode.format(HtmlUtil.escape(BBCode.normalise(text)), false);
    }

    public String getDate() {
        return DATE_FORMAT.format(this.dateSent);
    }

    public String getIsoDate() {
        return ISO_FORMAT.format(this.dateSent.atZone(ZoneId.systemDefault()));
    }

    public int getId() {
        return id;
    }

    public int getTargetId() {
        return targetId;
    }

    public int getSenderId() {
        return senderId;
    }

    public int getToId() {
        return toId;
    }

    public boolean isRead() {
        return isRead;
    }

    public String getSubject() {
        return subject;
    }

    public String getMessage() {
        return message;
    }

    public LocalDateTime getDateSent() {
        return dateSent;
    }

    public int getConversationId() {
        return conversationId;
    }

    public boolean isTrash() {
        return isTrash;
    }

    public String getSenderName() {
        return senderName;
    }

    public String getSenderFigure() {
        return senderFigure;
    }

    public String getToName() {
        return toName;
    }
}
