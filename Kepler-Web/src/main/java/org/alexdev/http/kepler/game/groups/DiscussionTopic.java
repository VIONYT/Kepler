package org.alexdev.http.kepler.game.groups;

import org.alexdev.kepler.game.wordfilter.WordfilterManager;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A discussion thread of a group forum (cms_forum_threads) with its last reply.
 */
public class DiscussionTopic {
    private final int id;
    private final int groupId;
    private String topicTitle;
    private final int creatorId;
    private final String creatorName;
    private final String lastReplyName;
    private final int replyCount;
    private boolean isOpen;
    private boolean isStickied;
    private final int views;
    private final LocalDateTime createdAt;
    private final LocalDateTime lastMessageAt;
    private final boolean isNew;

    public DiscussionTopic(int id, int groupId, String topicTitle, int creatorId, String creatorName, String lastReplyName, int replyCount,
                           boolean isOpen, boolean isStickied, int views, LocalDateTime createdAt, LocalDateTime lastMessageAt, boolean isNew) {
        this.id = id;
        this.groupId = groupId;
        this.topicTitle = topicTitle;
        this.creatorId = creatorId;
        this.creatorName = creatorName;
        this.lastReplyName = lastReplyName;
        this.replyCount = replyCount;
        this.isOpen = isOpen;
        this.isStickied = isStickied;
        this.views = views;
        this.createdAt = createdAt;
        this.lastMessageAt = lastMessageAt;
        this.isNew = isNew;
    }

    public void applyWordfilter() {
        this.topicTitle = WordfilterManager.filterSentence(this.topicTitle);
    }

    public static int getRepliesPerPage() {
        return Math.max(1, GameConfiguration.getInstance().getInteger("discussions.replies.per.page"));
    }

    public int getReplyPages() {
        return Math.max(1, (this.replyCount + getRepliesPerPage() - 1) / getRepliesPerPage());
    }

    /**
     * The last (up to 3) page numbers after page 1, for the page links in the topic list.
     */
    public List<Integer> getRecentPages() {
        List<Integer> pages = new ArrayList<>();

        for (int page = Math.max(2, this.getReplyPages() - 2); page <= this.getReplyPages(); page++) {
            pages.add(page);
        }

        return pages;
    }

    public String getCreatedDate(String pattern) {
        return this.createdAt.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
    }

    public String getLastMessage(String pattern) {
        return this.lastMessageAt.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
    }

    public int getId() {
        return id;
    }

    public int getGroupId() {
        return groupId;
    }

    public String getTopicTitle() {
        return topicTitle;
    }

    public void setTopicTitle(String topicTitle) {
        this.topicTitle = topicTitle;
    }

    public int getCreatorId() {
        return creatorId;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public String getLastReplyName() {
        return lastReplyName;
    }

    public int getReplyCount() {
        return replyCount;
    }

    public boolean isOpen() {
        return isOpen;
    }

    public void setOpen(boolean open) {
        isOpen = open;
    }

    public boolean isStickied() {
        return isStickied;
    }

    public void setStickied(boolean stickied) {
        isStickied = stickied;
    }

    public int getViews() {
        return views;
    }

    public boolean isNew() {
        return isNew;
    }
}
