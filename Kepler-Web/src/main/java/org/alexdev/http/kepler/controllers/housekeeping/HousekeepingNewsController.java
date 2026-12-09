package org.alexdev.http.kepler.controllers.housekeeping;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.dao.NewsDao;
import org.alexdev.http.kepler.game.news.NewsArticle;
import org.alexdev.http.kepler.game.news.NewsCategory;
import org.alexdev.http.kepler.util.BBCode;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.apache.commons.lang3.math.NumberUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

import static org.alexdev.http.kepler.controllers.housekeeping.HousekeepingController.*;

/**
 * News articles (site_articles) for the /articles pages: list, create, edit, delete, BBCode preview.
 * Moderators edit their own articles, administrators all of them.
 */
public class HousekeepingNewsController {
    private static final int MAX_STORY_LENGTH = 65535;
    // Topstory image file in <static.content.path>/c_images/Top_Story_Images/
    private static final Pattern TOPSTORY = Pattern.compile("[A-Za-z0-9_.-]{1,100}");
    // Image URLs are printed into src="" and CSS url(): http(s) or site path, no quotes, spaces or brackets
    private static final Pattern IMAGE_URL = Pattern.compile("(https?://|/)[^\\s()'\"\\\\<>]{0,490}");

    public static void articles(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/articles", "articles");

        if (template == null) {
            return;
        }

        template.set("articles", NewsDao.getArticles(true, 0, 250));
        render(webConnection, template, "News Articles");
    }

    /**
     * GET: empty editor, POST: create the article.
     */
    public static void create(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/articles_edit", "articles");

        if (template == null) {
            return;
        }

        if (SessionUtil.isPost(webConnection) && save(webConnection, template, 0)) {
            return;
        }

        template.set("categories", getCategories());
        template.set("currentDate", LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).toString());
        render(webConnection, template, "Create Article");
    }

    /**
     * GET ?id=: editor, POST id=: save the article.
     */
    public static void edit(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/articles_edit", "articles");

        if (template == null) {
            return;
        }

        NewsArticle article = getEditable(webConnection, template);

        if (article == null || (SessionUtil.isPost(webConnection) && save(webConnection, template, article.getId()))) {
            return;
        }

        if (template.get("article") == null) {
            template.set("article", article);
        }

        template.set("categories", getCategories());
        render(webConnection, template, "Edit Article");
    }

    /**
     * POST id=: delete the article.
     */
    public static void delete(WebConnection webConnection) {
        Template template = gate(webConnection, "housekeeping/articles", "articles");

        if (template == null) {
            return;
        }

        if (!SessionUtil.isPost(webConnection)) {
            webConnection.redirect(PATH + "/articles");
            return;
        }

        NewsArticle article = getEditable(webConnection, template);

        if (article == null) {
            return;
        }

        NewsDao.delete(article.getId());
        log(template, "housekeeping", -1, "Deleted news article " + article.getId(), article.getTitle());
        alert(webConnection, "success", "Successfully deleted the article");
        webConnection.redirect(PATH + "/articles");
    }

    /**
     * POST body=: the full story as it will be shown (escaped + BBCode).
     */
    public static void preview(WebConnection webConnection) {
        if (gate(webConnection, "housekeeping/articles", "articles") == null) {
            return;
        }

        String body = SessionUtil.getRawPost(webConnection, "body");
        webConnection.send(BBCode.format(HtmlUtil.escape(BBCode.normalise(body.length() > MAX_STORY_LENGTH ? "" : body)), true));
    }

    /**
     * The article of the "id" parameter, if this staff member may change it; otherwise answers and returns null.
     */
    private static NewsArticle getEditable(WebConnection webConnection, Template template) {
        NewsArticle article = NewsDao.get(intParam(webConnection, "id"));
        PlayerDetails user = ((Access) template.get("hk")).getUser();

        if (article == null) {
            alert(webConnection, "danger", "The article does not exist");
            webConnection.redirect(PATH + "/articles");
            return null;
        }

        if (article.getAuthorId() != user.getId() && !hasPermission(user, "articles/any")) {
            alert(webConnection, "danger", "You can only change your own articles");
            webConnection.redirect(PATH + "/articles");
            return null;
        }

        return article;
    }

    /**
     * Validate and save the posted form. Returns true if saved (redirected); false = show the form again with the alert.
     */
    private static boolean save(WebConnection webConnection, Template template, int id) {
        String title = post(webConnection, "title");
        String shortStory = post(webConnection, "shortstory");
        String fullStory = SessionUtil.getRawPost(webConnection, "fullstory");
        String topStory = post(webConnection, "topstory");
        String topStoryOverride = post(webConnection, "topstoryOverride");
        String articleImage = post(webConnection, "articleimage");
        String authorOverride = post(webConnection, "authorOverride");
        String error = null;

        LocalDateTime date = LocalDateTime.now();

        try {
            if (!post(webConnection, "datePublished").isEmpty()) {
                date = LocalDateTime.parse(post(webConnection, "datePublished"));
            }
        } catch (DateTimeParseException e) {
            error = "The publish date is not valid";
        }

        List<Integer> categoryIds = new ArrayList<>();
        List<NewsCategory> categories = getCategories();

        for (String value : postAll(webConnection, "categories")) {
            int categoryId = NumberUtils.toInt(value, -1);

            if (categories.stream().anyMatch(c -> c.getId() == categoryId) && !categoryIds.contains(categoryId)) {
                categoryIds.add(categoryId);
            }
        }

        if (title.isEmpty() || title.length() > 64) {
            error = "The title must be 1 to 64 characters";
        } else if (shortStory.length() > MAX_STORY_LENGTH || fullStory.length() > MAX_STORY_LENGTH) {
            error = "The story is too long";
        } else if (authorOverride.length() > 50) {
            error = "The author override can be at most 50 characters";
        } else if (!topStory.isEmpty() && !TOPSTORY.matcher(topStory).matches()) {
            error = "The topstory image must be a file name (letters, numbers, _ . -)";
        } else if ((!topStoryOverride.isEmpty() && !IMAGE_URL.matcher(topStoryOverride).matches()) ||
                (!articleImage.isEmpty() && !IMAGE_URL.matcher(articleImage).matches())) {
            error = "Image URLs must start with http://, https:// or / and contain no spaces, quotes or brackets";
        } else if (date.getYear() < 2000 || date.getYear() > 2999) {
            error = "The publish date is not valid";
        }

        boolean published = "true".equals(post(webConnection, "published"));
        boolean futurePublished = "true".equals(post(webConnection, "futurePublished"));
        int articleId = -1;

        if (error == null) {
            articleId = NewsDao.save(id, title, ((Access) template.get("hk")).getUser().getId(), authorOverride, shortStory, fullStory, date,
                    topStory.isEmpty() ? "300x187_TS_xantial" : topStory, topStoryOverride, articleImage, published, futurePublished, categoryIds);
            error = articleId < 0 ? "The article could not be saved" : null;
        }

        if (error != null) {
            // show the form again with what was typed
            template.set("article", new NewsArticle(id, title, 0, authorOverride, shortStory, fullStory, date, topStory, topStoryOverride,
                    articleImage, String.join(",", categoryIds.stream().map(String::valueOf).toList()), published, futurePublished));
            alert(webConnection, "danger", error);
            return false;
        }

        log(template, "housekeeping", -1, (id == 0 ? "Created" : "Edited") + " news article " + articleId, title);
        alert(webConnection, "success", "The article was saved");
        webConnection.redirect(PATH + "/articles");
        return true;
    }

    private static List<NewsCategory> getCategories() {
        List<NewsCategory> categories = new ArrayList<>(NewsDao.getCategories().values());
        categories.sort(Comparator.comparingInt(NewsCategory::getId));
        return categories;
    }
}
