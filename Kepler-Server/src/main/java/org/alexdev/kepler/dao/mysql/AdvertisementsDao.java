package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.game.ads.Advertisement;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdvertisementsDao {
    /**
     * Get the enabled room ads, grouped by room id. Room loading ads (is_loading_ad) are not supported by v14.
     */
    public static Map<Integer, List<Advertisement>> getAds() {
        Map<Integer, List<Advertisement>> roomAds = new HashMap<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT room_id, image, url FROM rooms_ads WHERE enabled = 1 AND is_loading_ad = 0 AND image <> ''", sqlConnection);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                int roomId = resultSet.getInt("room_id");
                roomAds.computeIfAbsent(roomId, k -> new ArrayList<>()).add(new Advertisement(roomId, resultSet.getString("image"), resultSet.getString("url")));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            if (resultSet != null) Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return roomAds;
    }
}
