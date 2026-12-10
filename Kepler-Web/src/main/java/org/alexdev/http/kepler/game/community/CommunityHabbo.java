package org.alexdev.http.kepler.game.community;

/**
 * A user in the "Random Habbos" box on the community page.
 *
 * @param id the user id
 * @param name the user name
 * @param figure the v14 figure string
 * @param motto the motto
 * @param createdAt the account creation date (formatted)
 * @param online whether the user is online and shows it (online_status_visible)
 */
public record CommunityHabbo(int id, String name, String figure, String motto, String createdAt, boolean online) {
    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getFigure() {
        return figure;
    }

    public String getMotto() {
        return motto;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public boolean isOnline() {
        return online;
    }
}
