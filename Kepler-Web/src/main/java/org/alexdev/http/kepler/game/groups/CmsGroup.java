package org.alexdev.http.kepler.game.groups;

import org.alexdev.kepler.dao.mysql.GroupMemberDao;
import org.alexdev.kepler.game.groups.GroupMember;
import org.alexdev.kepler.game.groups.GroupMemberRank;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * A group as the website sees it (groups_details with all columns). The game server only reads name, badge and
 * members; the getters are used by the group templates.
 */
public class CmsGroup {
    public static final int TYPE_OPEN = 0;
    public static final int TYPE_EXCLUSIVE = 1;
    public static final int TYPE_CLOSED = 2;
    public static final int TYPE_LARGE = 3;

    public static final int FORUM_PUBLIC = 0;
    public static final int FORUM_PRIVATE = 1;

    public static final int TOPICS_EVERYONE = 0;
    public static final int TOPICS_MEMBERS = 1;
    public static final int TOPICS_ADMINS = 2;

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);

    private final int id;
    private String name;
    private String description;
    private final int ownerId;
    private int roomId;
    private final String badge;
    private final String background;
    private int groupType;
    private int forumType;
    private int forumPermission;
    private String alias;
    private final LocalDateTime createdAt;

    public CmsGroup(int id, String name, String description, int ownerId, int roomId, String badge, String background,
                    int groupType, int forumType, int forumPermission, String alias, LocalDateTime createdAt) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.ownerId = ownerId;
        this.roomId = roomId;
        this.badge = badge;
        this.background = background;
        this.groupType = groupType;
        this.forumType = forumType;
        this.forumPermission = forumPermission;
        this.alias = alias == null ? "" : alias;
        this.createdAt = createdAt;
    }

    /**
     * The membership of a user: the owner (no row needed) or a member that is not pending.
     *
     * @return the member, or null
     */
    public GroupMember getMember(int userId) {
        if (userId == this.ownerId) {
            return new GroupMember(userId, this.id, false, GroupMemberRank.OWNER.getRankId());
        }

        GroupMember member = userId > 0 ? GroupMemberDao.getMember(this.id, userId) : null;
        return member == null || member.isPending() || member.getMemberRank() == null ? null : member;
    }

    public boolean isMember(int userId) {
        return this.getMember(userId) != null;
    }

    public boolean isPendingMember(int userId) {
        if (userId == this.ownerId || userId <= 0) {
            return false;
        }

        GroupMember member = GroupMemberDao.getMember(this.id, userId);
        return member != null && member.isPending();
    }

    public boolean hasAdministrator(int userId) {
        return isAdmin(this.getMember(userId));
    }

    public static boolean isAdmin(GroupMember member) {
        return member != null && (member.getMemberRank() == GroupMemberRank.OWNER || member.getMemberRank() == GroupMemberRank.ADMINISTRATOR);
    }

    /**
     * Public forums can be read by everyone (also guests), private ones by members.
     */
    public boolean canViewForum(GroupMember member) {
        return this.forumType == FORUM_PUBLIC || member != null;
    }

    /**
     * New threads: everyone who can read the forum, members only or admins only (forum_premission).
     */
    public boolean canPostTopic(GroupMember member) {
        if (!this.canViewForum(member)) {
            return false;
        }

        return switch (this.forumPermission) {
            case TOPICS_MEMBERS -> member != null;
            case TOPICS_ADMINS -> isAdmin(member);
            default -> true;
        };
    }

    /**
     * Link to the group page (alias if set, else the id).
     */
    public String generateClickLink() {
        return GameConfiguration.getInstance().getString("site.path") + this.getPath();
    }

    public String getPath() {
        return this.alias.isEmpty() ? "/groups/" + this.id + "/id" : "/groups/" + this.alias;
    }

    public String getCreatedDate() {
        return this.createdAt == null ? "" : this.createdAt.format(DATE_FORMAT);
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getOwnerId() {
        return ownerId;
    }

    public int getRoomId() {
        return roomId;
    }

    public void setRoomId(int roomId) {
        this.roomId = roomId;
    }

    public String getBadge() {
        return badge == null ? "" : badge.replaceAll("[^a-zA-Z0-9]", "");
    }

    public String getBackground() {
        return background;
    }

    public int getGroupType() {
        return groupType;
    }

    public void setGroupType(int groupType) {
        this.groupType = groupType;
    }

    public int getForumType() {
        return forumType;
    }

    public void setForumType(int forumType) {
        this.forumType = forumType;
    }

    public int getForumPermission() {
        return forumPermission;
    }

    public void setForumPermission(int forumPermission) {
        this.forumPermission = forumPermission;
    }

    public String getAlias() {
        return alias;
    }

    public void setAlias(String alias) {
        this.alias = alias == null ? "" : alias;
    }
}
