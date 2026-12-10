package org.alexdev.kepler.game.groups;

import org.alexdev.kepler.dao.mysql.GroupMemberDao;

public class Group {
    private final int id;
    private final String name;
    private final String description;
    private final int ownerId;
    private final int roomId;
    private final String badge;

    public Group(int id, String name, String description, int ownerId, int roomId, String badge) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.ownerId = ownerId;
        this.roomId = roomId;
        this.badge = badge;
    }

    /**
     * Get the membership of a user, the owner has no membership row.
     *
     * @param userId the user id
     * @return the member, or null if the user isn't a (non-pending) member
     */
    public GroupMember getMember(int userId) {
        if (this.ownerId == userId) {
            return new GroupMember(this.ownerId, this.id, false, GroupMemberRank.OWNER.getRankId());
        }

        var member = GroupMemberDao.getMember(this.id, userId);

        if (member == null || member.isPending() || member.getMemberRank() == null) {
            return null;
        }

        return member;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public int getOwnerId() {
        return ownerId;
    }

    public int getRoomId() {
        return roomId;
    }

    public String getBadge() {
        return badge == null ? "" : badge.replaceAll("[^a-zA-Z0-9]", "");
    }
}
