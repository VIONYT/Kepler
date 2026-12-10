package org.alexdev.kepler.game.groups;

public class GroupMember {
    private final int userId;
    private final int groupId;
    private final boolean isPending;
    private final GroupMemberRank memberRank;

    public GroupMember(int userId, int groupId, boolean isPending, int memberRank) {
        this.userId = userId;
        this.groupId = groupId;
        this.isPending = isPending;
        this.memberRank = GroupMemberRank.getByRankId(memberRank);
    }

    public int getUserId() {
        return userId;
    }

    public int getGroupId() {
        return groupId;
    }

    public boolean isPending() {
        return isPending;
    }

    public GroupMemberRank getMemberRank() {
        return memberRank;
    }
}
