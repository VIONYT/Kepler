package org.alexdev.http.kepler.game.news;

import org.alexdev.http.kepler.util.BBCode;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * News article (table site_articles). Title and short story are plain text (escaped by the templates), the full
 * story is BBCode, see {@link #getEscapedStory()}.
 */
public class NewsArticle {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("EEE dd MMM, yyyy", Locale.ENGLISH);

    private final int id;
    private final String title;
    private final int authorId;
    private final String authorOverride;
    private final String shortStory;
    private final String fullStory;
    private final LocalDateTime createdAt;
    private final String topStory;
    private final String topStoryOverride;
    private final String articleImage;
    private final List<NewsCategory> categories = new ArrayList<>();
    private final boolean published;
    private final boolean futurePublished;

    public NewsArticle(int id, String title, int authorId, String authorOverride, String shortStory, String fullStory, LocalDateTime createdAt,
                       String topStory, String topStoryOverride, String articleImage, String categoryIds, boolean published, boolean futurePublished) {
        this.id = id;
        this.title = title == null ? "" : title;
        this.authorId = authorId;
        this.authorOverride = authorOverride == null ? "" : authorOverride;
        this.shortStory = shortStory == null ? "" : shortStory;
        this.fullStory = fullStory == null ? "" : fullStory;
        this.createdAt = createdAt;
        this.topStory = topStory == null ? "" : topStory;
        this.topStoryOverride = topStoryOverride == null ? "" : topStoryOverride;
        this.articleImage = articleImage == null ? "" : articleImage;
        this.published = published;
        this.futurePublished = futurePublished;

        if (categoryIds != null && !categoryIds.isEmpty()) {
            for (String categoryId : categoryIds.split(",")) {
                var category = NewsManager.getCategoryById(Integer.parseInt(categoryId));

                if (category != null) {
                    this.categories.add(category);
                }
            }
        }
    }

    /**
     * Placeholder when there is no article at all.
     */
    public static NewsArticle noNews() {
        return new NewsArticle(0, "No news", 0, "Hotel Staff", "", "There is no news.", LocalDateTime.now(), "", "", "", null, true, false);
    }

    /**
     * Author name: the override, else the username of author_id.
     */
    public String getAuthor() {
        if (!this.authorOverride.isEmpty()) {
            return this.authorOverride;
        }

        String name = PlayerDao.getName(this.authorId);
        return name == null ? "Hotel Staff" : name;
    }

    /**
     * Url part "{id}-{title-slug}"; only the id is used to find the article.
     */
    public String getUrl() {
        String slug = this.title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return slug.isEmpty() ? String.valueOf(this.id) : this.id + "-" + slug;
    }

    /**
     * Top story image for the news box on /me.
     */
    public String getLiveTopStory() {
        if (!this.topStoryOverride.isEmpty()) {
            return this.topStoryOverride;
        }

        return GameConfiguration.getInstance().getString("static.content.path") + "/c_images/Top_Story_Images/" + this.topStory;
    }

    /**
     * Full story as safe HTML: escaped, then BBCode (with images). Print with {@code | raw}.
     */
    public String getEscapedStory() {
        return BBCode.format(HtmlUtil.escape(BBCode.normalise(this.fullStory)), true);
    }

    public String getDate() {
        return DATE_FORMAT.format(this.createdAt);
    }

    public int getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public int getAuthorId() {
        return authorId;
    }

    public String getShortStory() {
        return shortStory;
    }

    public String getFullStory() {
        return fullStory;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getTopStory() {
        return topStory;
    }

    public String getArticleImage() {
        return articleImage;
    }

    public List<NewsCategory> getCategories() {
        return categories;
    }

    public boolean isPublished() {
        return published;
    }

    public boolean isFuturePublished() {
        return futurePublished;
    }

    public String getAuthorOverride() {
        return authorOverride;
    }

    public String getTopStoryOverride() {
        return topStoryOverride;
    }

    /**
     * Publish date for the housekeeping editor (datetime-local input).
     */
    public String getDateInput() {
        return this.createdAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
    }
}
