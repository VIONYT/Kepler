package org.alexdev.http.kepler.game.groups;

import org.alexdev.kepler.game.groups.GroupMemberRank;

/**
 * A row of the member lists (member widget, member management): the user and their rank in the group.
 *
 * @param favourite whether the group is the user's favourite group
 */
public record GroupMemberEntry(int id, String name, String figure, String createdAt, GroupMemberRank memberRank, boolean favourite) {
    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getFigure() {
        return figure;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public GroupMemberRank getMemberRank() {
        return memberRank;
    }

    public boolean isFavourite() {
        return favourite;
    }
}
