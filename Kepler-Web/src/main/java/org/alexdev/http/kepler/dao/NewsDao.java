package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.news.NewsArticle;
import org.alexdev.http.kepler.game.news.NewsCategory;
import org.alexdev.kepler.dao.Storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class NewsDao {
    private static final String SELECT = "SELECT *, (SELECT GROUP_CONCAT(category_id) FROM site_articles_categories " +
            "WHERE article_id = site_articles.id) AS categories FROM site_articles ";

    /**
     * Newest articles first.
     *
     * @param includeDrafts also unpublished articles (staff)
     * @param categoryId only this category, 0 = all
     * @param limit max. articles
     * @return the articles
     */
    public static List<NewsArticle> getArticles(boolean includeDrafts, int categoryId, int limit) {
        List<NewsArticle> articles = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(SELECT + "WHERE (? OR is_published = 1) AND (? = 0 OR EXISTS " +
                    "(SELECT 1 FROM site_articles_categories WHERE article_id = site_articles.id AND category_id = ?)) " +
                    "ORDER BY created_at DESC, id DESC LIMIT ?", sqlConnection);
            preparedStatement.setBoolean(1, includeDrafts);
            preparedStatement.setInt(2, categoryId);
            preparedStatement.setInt(3, categoryId);
            preparedStatement.setInt(4, limit);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                articles.add(fill(resultSet));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return articles;
    }

    /**
     * Get an article (also unpublished ones, the caller checks).
     *
     * @param id the article id
     * @return the article, or null
     */
    public static NewsArticle get(int id) {
        NewsArticle article = null;

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare(SELECT + "WHERE id = ? LIMIT 1", sqlConnection);
            preparedStatement.setInt(1, id);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                article = fill(resultSet);
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return article;
    }

    /**
     * All news categories by id.
     *
     * @return the categories
     */
    public static Map<Integer, NewsCategory> getCategories() {
        Map<Integer, NewsCategory> categories = new HashMap<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM article_categories", sqlConnection);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                categories.put(resultSet.getInt("id"), new NewsCategory(resultSet.getInt("id"), resultSet.getString("label"), resultSet.getString("category_index")));
            }
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return categories;
    }

    /**
     * Publish articles marked "publish in the future" whose date has passed.
     */
    public static void publishFutureArticles() {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("UPDATE site_articles SET is_published = 1 WHERE is_published = 0 AND is_future_published = 1 AND created_at <= NOW()", sqlConnection);
            preparedStatement.executeUpdate();
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    private static NewsArticle fill(ResultSet resultSet) throws SQLException {
        return new NewsArticle(resultSet.getInt("id"), resultSet.getString("title"), resultSet.getInt("author_id"),
                resultSet.getString("author_override"), resultSet.getString("short_story"), resultSet.getString("full_story"),
                resultSet.getTimestamp("created_at").toLocalDateTime(), resultSet.getString("topstory"),
                resultSet.getString("topstory_override"), resultSet.getString("article_image"), resultSet.getString("categories"),
                resultSet.getBoolean("is_published"));
    }
}
