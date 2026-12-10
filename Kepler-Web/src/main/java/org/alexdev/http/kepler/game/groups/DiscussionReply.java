package org.alexdev.http.kepler.game.groups;

import org.alexdev.http.kepler.util.BBCode;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.kepler.game.wordfilter.WordfilterManager;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * A post of a discussion thread (cms_forum_replies) with the author's details.
 */
public class DiscussionReply {
    private final int id;
    private final int userId;
    private String message;
    private final String username;
    private final String figure;
    private final boolean isOnline;
    private final String badge;
    private final int groupId;
    private final String groupBadge;
    private final int forumMessages;
    private final boolean isEdited;
    private final boolean isDeleted;
    private final LocalDateTime createdAt;
    private final LocalDateTime modifiedAt;
    private final boolean isNew;

    public DiscussionReply(int id, int userId, String message, String username, String figure, boolean isOnline, String badge,
                           int groupId, String groupBadge, int forumMessages, boolean isEdited, boolean isDeleted,
                           LocalDateTime createdAt, LocalDateTime modifiedAt, boolean isNew) {
        this.id = id;
        this.userId = userId;
        this.message = message;
        this.username = username;
        this.figure = figure;
        this.isOnline = isOnline;
        this.badge = badge;
        this.groupId = groupId;
        this.groupBadge = groupBadge;
        this.forumMessages = forumMessages;
        this.isEdited = isEdited;
        this.isDeleted = isDeleted;
        this.createdAt = createdAt;
        this.modifiedAt = modifiedAt;
        this.isNew = isNew;
    }

    public void applyWordfilter() {
        this.message = WordfilterManager.filterSentence(this.message);
    }

    /**
     * The message as safe HTML (escaped + BBCode without images), print with | raw.
     */
    public String getFormattedMessage() {
        return format(this.message);
    }

    public static String format(String message) {
        return BBCode.format(HtmlUtil.escape(BBCode.normalise(message)), false);
    }

    public String getCreatedDate(String pattern) {
        return this.createdAt.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
    }

    public String getEditedDate(String pattern) {
        return this.modifiedAt.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
    }

    public int getId() {
        return id;
    }

    public int getUserId() {
        return userId;
    }

    public String getMessage() {
        return message;
    }

    public String getUsername() {
        return username;
    }

    public String getFigure() {
        return figure;
    }

    public boolean isOnline() {
        return isOnline;
    }

    public boolean hasBadge() {
        return badge != null && !badge.isEmpty();
    }

    public String getEquippedBadge() {
        return badge;
    }

    public int getGroupId() {
        return groupId;
    }

    public boolean hasGroupBadge() {
        return groupBadge != null && !groupBadge.isEmpty();
    }

    public String getGroupBadge() {
        return groupBadge == null ? "" : groupBadge.replaceAll("[^a-zA-Z0-9]", "");
    }

    public int getForumMessages() {
        return forumMessages;
    }

    public boolean isEdited() {
        return isEdited;
    }

    public boolean isDeleted() {
        return isDeleted;
    }

    public boolean isNew() {
        return isNew;
    }
}
