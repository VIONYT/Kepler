package org.alexdev.http.kepler.game.homes;

import org.alexdev.http.kepler.util.BBCode;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.kepler.game.wordfilter.WordfilterManager;

/**
 * Guestbook entry (cms_guestbook_entries) with the author's name, figure and online status.
 */
public class GuestbookEntry {
    private final int id;
    private final int userId;
    private final int homeId;
    private final int groupId;
    private String message;
    private final String createdAt;
    private final String authorName;
    private final String authorFigure;
    private final boolean authorOnline;

    public GuestbookEntry(int id, int userId, int homeId, int groupId, String message, String createdAt, String authorName, String authorFigure, boolean authorOnline) {
        this.id = id;
        this.userId = userId;
        this.homeId = homeId;
        this.groupId = groupId;
        this.message = message;
        this.createdAt = createdAt;
        this.authorName = authorName;
        this.authorFigure = authorFigure;
        this.authorOnline = authorOnline;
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

    public int getId() {
        return id;
    }

    public int getUserId() {
        return userId;
    }

    public int getHomeId() {
        return homeId;
    }

    public int getGroupId() {
        return groupId;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public String getAuthorName() {
        return authorName;
    }

    public String getAuthorFigure() {
        return authorFigure;
    }

    public boolean isAuthorOnline() {
        return authorOnline;
    }
}
