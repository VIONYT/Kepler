package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

public class WordfilterDao {
    /**
     * Get the words replaced by the wordfilter.
     */
    public static List<String> getBadWords() {
        List<String> words = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT word FROM wordfilter", sqlConnection);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                words.add(resultSet.getString("word"));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            if (resultSet != null) Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return words;
    }
}
