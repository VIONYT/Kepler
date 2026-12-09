package org.alexdev.http.kepler.game.homes;

/**
 * Account values of a home owner that PlayerDetails does not load (users.created_at, is_online, profile_visible).
 *
 * @param createdAt the account creation date (formatted)
 * @param online whether the user is online and shows it (online_status_visible)
 * @param visible whether the home may be shown to normal users (profile_visible)
 */
public record HomeProfile(String createdAt, boolean online, boolean visible) {
    public String getCreatedAt() {
        return createdAt;
    }

    public boolean isOnline() {
        return online;
    }
}
