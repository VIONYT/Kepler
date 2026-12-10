package org.alexdev.http.kepler.controllers.site;

import io.netty.handler.codec.http.HttpResponseStatus;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.duckhttpd.util.config.Settings;
import org.alexdev.http.kepler.dao.NewsDao;
import org.alexdev.http.kepler.game.news.NewsArticle;
import org.alexdev.http.kepler.game.news.NewsCategory;
import org.alexdev.http.kepler.game.news.NewsManager;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.player.PlayerRank;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public class NewsController {
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

    // /articles[/{id}[-slug]][/[in/]archive | /[in/]category/{index}]
    private static final Pattern NEWS_PATH = Pattern.compile("/articles(?:/(\\d{1,9})(?:-[^/]*)?)?(?:/(?:in/)?(?:(archive)|category/([^/]+)))?/?");

    /**
     * News page: newest (or the requested) article plus the article list. The list is grouped by date
     * (today ... this year), or by month for the archive and a category. Missing/unpublished articles and
     * unknown categories are 404.
     */
    public static void articles(WebConnection webConnection) {
        var matcher = NEWS_PATH.matcher(webConnection.getRouteRequest());

        if (!matcher.matches()) {
            notFound(webConnection);
            return;
        }

        var template = webConnection.template("news_articles");
        boolean includeDrafts = canSeeDrafts((PlayerDetails) template.get("playerDetails"));
        boolean archive = matcher.group(2) != null;
        NewsCategory category = null;

        if (matcher.group(3) != null) {
            category = NewsManager.getCategoryByIndex(matcher.group(3));

            if (category == null) {
                notFound(webConnection);
                return;
            }
        }

        int categoryId = category == null ? 0 : category.getId();
        NewsArticle current;

        if (matcher.group(1) != null) {
            current = NewsDao.get(Integer.parseInt(matcher.group(1)));

            if (current == null || (!current.isPublished() && !includeDrafts)) {
                notFound(webConnection);
                return;
            }
        } else {
            current = NewsDao.getArticles(includeDrafts, categoryId, 1).stream().findFirst().orElse(NewsArticle.noNews());
        }

        // the list only needs titles; the date view shows nothing older than a year (see setDateGroups)
        LocalDateTime now = LocalDateTime.now();
        List<NewsArticle> articles = NewsDao.getTitles(includeDrafts, categoryId,
                archive || category != null ? null : now.minusDays(now.toLocalDate().lengthOfYear()));

        webConnection.session().set("page", "news");
        template.set("newsPage", "news");
        template.set("currentArticle", current);
        template.set("archiveView", archive);
        template.set("monthlyView", archive || category != null);
        template.set("urlSuffix", archive ? "/in/archive" : category != null ? "/in/category/" + category.getIndex() : "");

        if (archive || category != null) {
            Map<String, List<NewsArticle>> months = new LinkedHashMap<>();

            for (var article : articles) {
                months.computeIfAbsent(MONTH_FORMAT.format(article.getCreatedAt()), k -> new ArrayList<>()).add(article);
            }

            template.set("months", months);
        } else {
            setDateGroups(template, articles);
        }

        template.render();
    }

    /**
     * Today, yesterday, last 7 days, last month, and the past year only when the others are empty (like upstream).
     */
    private static void setDateGroups(Template template, List<NewsArticle> articles) {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        List<NewsArticle> todayList = new ArrayList<>(), yesterday = new ArrayList<>(), week = new ArrayList<>(),
                month = new ArrayList<>(), year = new ArrayList<>();

        for (var article : articles) {
            LocalDateTime created = article.getCreatedAt();

            if (created.toLocalDate().equals(today)) {
                todayList.add(article);
            } else if (created.toLocalDate().equals(today.minusDays(1))) {
                yesterday.add(article);
            } else if (now.isBefore(created.plusDays(7))) {
                week.add(article);
            } else if (now.isBefore(created.plusDays(today.lengthOfMonth()))) {
                month.add(article);
            } else if (now.isBefore(created.plusDays(today.lengthOfYear()))) {
                year.add(article);
            }
        }

        boolean recent = !todayList.isEmpty() || !yesterday.isEmpty() || !week.isEmpty() || !month.isEmpty();

        template.set("articlesToday", todayList);
        template.set("articlesYesterday", yesterday);
        template.set("articlesThisWeek", week);
        template.set("articlesThisMonth", month);
        template.set("articlesPastYear", recent ? List.of() : year);
    }

    /**
     * Staff (rank >= community manager) also see unpublished articles, marked as draft.
     *
     * @param playerDetails the logged in user, or null
     * @return true, if drafts are shown
     */
    public static boolean canSeeDrafts(PlayerDetails playerDetails) {
        return playerDetails != null && playerDetails.getRank().getRankId() >= PlayerRank.COMMUNITY_MANAGER.getRankId();
    }

    private static void notFound(WebConnection webConnection) {
        webConnection.send(Settings.getInstance().getDefaultResponses().getResponse(HttpResponseStatus.NOT_FOUND, webConnection));
    }
}
