package org.alexdev.http.kepler.game.community;

/**
 * A room as the community lists show it.
 *
 * @param id the room id
 * @param name the room name
 * @param description the room description
 * @param ownerId the owner id, 0 for public rooms and rooms that hide their owner (rooms.showname = 0)
 * @param ownerName the owner name, empty when ownerId is 0
 * @param occupancyLevel 0 (empty) to 5 (full), the room-occupancy-N css class
 */
public record CommunityRoom(int id, String name, String description, int ownerId, String ownerName, int occupancyLevel) {
    /**
     * Occupancy level as Havana's rooms.css shows it.
     */
    public static int occupancyLevel(int visitorsNow, int visitorsMax) {
        if (visitorsNow <= 0 || visitorsMax <= 0) {
            return 0;
        }

        int percentage = visitorsNow * 100 / visitorsMax;
        return percentage >= 99 ? 5 : percentage > 65 ? 4 : percentage > 32 ? 3 : 2;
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

    public String getOwnerName() {
        return ownerName;
    }

    public int getOccupancyLevel() {
        return occupancyLevel;
    }
}
