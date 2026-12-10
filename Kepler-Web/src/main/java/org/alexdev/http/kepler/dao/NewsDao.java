package org.alexdev.http.kepler.dao;

import org.alexdev.http.kepler.game.news.NewsArticle;
import org.alexdev.http.kepler.game.news.NewsCategory;
import org.alexdev.kepler.dao.Storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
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
        return list(false, includeDrafts, categoryId, null, limit);
    }

    /**
     * Newest articles first, only what the article list shows (id, title, date, draft): no story, author, images or
     * categories.
     *
     * @param includeDrafts also unpublished articles (staff)
     * @param categoryId only this category, 0 = all
     * @param since only articles created after this, null = all
     * @return the articles
     */
    public static List<NewsArticle> getTitles(boolean includeDrafts, int categoryId, LocalDateTime since) {
        return list(true, includeDrafts, categoryId, since, Integer.MAX_VALUE);
    }

    private static List<NewsArticle> list(boolean titles, boolean includeDrafts, int categoryId, LocalDateTime since, int limit) {
        List<NewsArticle> articles = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare((titles ? "SELECT id, title, created_at, is_published FROM site_articles " : SELECT) +
                    "WHERE (? OR is_published = 1) AND (? = 0 OR EXISTS " +
                    "(SELECT 1 FROM site_articles_categories WHERE article_id = site_articles.id AND category_id = ?)) " +
                    "AND (? IS NULL OR created_at > ?) ORDER BY created_at DESC, id DESC LIMIT ?", sqlConnection);
            preparedStatement.setBoolean(1, includeDrafts);
            preparedStatement.setInt(2, categoryId);
            preparedStatement.setInt(3, categoryId);
            preparedStatement.setTimestamp(4, since == null ? null : Timestamp.valueOf(since));
            preparedStatement.setTimestamp(5, since == null ? null : Timestamp.valueOf(since));
            preparedStatement.setInt(6, limit);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                articles.add(titles ? new NewsArticle(resultSet.getInt("id"), resultSet.getString("title"), 0, null, null, null,
                        resultSet.getTimestamp("created_at").toLocalDateTime(), null, null, null, null,
                        resultSet.getBoolean("is_published"), false) : fill(resultSet));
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

    /**
     * Create or update an article (housekeeping) and replace its categories.
     *
     * @param id the article id, 0 = new article
     * @return the article id, -1 on error
     */
    public static int save(int id, String title, int authorId, String authorOverride, String shortStory, String fullStory, LocalDateTime createdAt,
                           String topStory, String topStoryOverride, String articleImage, boolean published, boolean futurePublished, List<Integer> categoryIds) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            sqlConnection.setAutoCommit(false);

            if (id == 0) {
                preparedStatement = sqlConnection.prepareStatement("INSERT INTO site_articles (title, author_override, short_story, full_story, " +
                        "created_at, topstory, topstory_override, article_image, is_published, is_future_published, author_id) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            } else {
                preparedStatement = sqlConnection.prepareStatement("UPDATE site_articles SET title = ?, author_override = ?, short_story = ?, " +
                        "full_story = ?, created_at = ?, topstory = ?, topstory_override = ?, article_image = ?, is_published = ?, " +
                        "is_future_published = ? WHERE id = ?");
            }

            preparedStatement.setString(1, title);
            preparedStatement.setString(2, authorOverride);
            preparedStatement.setString(3, shortStory);
            preparedStatement.setString(4, fullStory);
            preparedStatement.setTimestamp(5, Timestamp.valueOf(createdAt));
            preparedStatement.setString(6, topStory);
            preparedStatement.setString(7, topStoryOverride);
            preparedStatement.setString(8, articleImage);
            preparedStatement.setBoolean(9, published);
            preparedStatement.setBoolean(10, futurePublished);
            preparedStatement.setInt(11, id == 0 ? authorId : id);
            preparedStatement.executeUpdate();

            if (id == 0) {
                resultSet = preparedStatement.getGeneratedKeys();
                id = resultSet.next() ? resultSet.getInt(1) : -1;
            }

            Storage.closeSilently(preparedStatement);
            preparedStatement = sqlConnection.prepareStatement("DELETE FROM site_articles_categories WHERE article_id = ?");
            preparedStatement.setInt(1, id);
            preparedStatement.executeUpdate();
            Storage.closeSilently(preparedStatement);

            preparedStatement = sqlConnection.prepareStatement("INSERT INTO site_articles_categories (article_id, category_id) VALUES (?, ?)");

            for (int categoryId : categoryIds) {
                preparedStatement.setInt(1, id);
                preparedStatement.setInt(2, categoryId);
                preparedStatement.addBatch();
            }

            preparedStatement.executeBatch();
            sqlConnection.commit();
            return id;
        } catch (Exception e) {
            try {
                if (sqlConnection != null) {
                    sqlConnection.rollback();
                }
            } catch (Exception ignored) {
                // the connection is broken, nothing was written
            }

            Storage.logError(e);
            return -1;
        } finally {
            try {
                if (sqlConnection != null) {
                    sqlConnection.setAutoCommit(true);
                }
            } catch (Exception ignored) {
                // pool drops broken connections
            }

            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    /**
     * Delete an article and its categories.
     *
     * @return true, if it existed
     */
    public static boolean delete(int id) {
        return HousekeepingDao.update("DELETE FROM site_articles_categories WHERE article_id = ?", id) >= 0 &&
                HousekeepingDao.update("DELETE FROM site_articles WHERE id = ?", id) > 0;
    }

    private static NewsArticle fill(ResultSet resultSet) throws SQLException {
        return new NewsArticle(resultSet.getInt("id"), resultSet.getString("title"), resultSet.getInt("author_id"),
                resultSet.getString("author_override"), resultSet.getString("short_story"), resultSet.getString("full_story"),
                resultSet.getTimestamp("created_at").toLocalDateTime(), resultSet.getString("topstory"),
                resultSet.getString("topstory_override"), resultSet.getString("article_image"), resultSet.getString("categories"),
                resultSet.getBoolean("is_published"), resultSet.getBoolean("is_future_published"));
    }
}
