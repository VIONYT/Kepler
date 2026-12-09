package org.alexdev.http.kepler.controllers.site;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.dao.AccountDao;
import org.alexdev.http.kepler.dao.CommunityDao;
import org.alexdev.http.kepler.util.HomeUtil;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Info pages: games with high scores, FAQ, tags (search users/groups by users_tags, tag fight).
 * Not ported: monthly high scores (v14 keeps only all-time points in users), Wobble Squabble scores (no points
 * column), tag match (an empty stub upstream) and adding/removing tags (the CMS/DB manages users_tags).
 */
public class PagesController {
    private static final int HIGHSCORES_PAGE_SIZE = 10;
    private static final int MAX_TAG_LENGTH = 20;

    /**
     * /games: high scores of BattleBall (default) or SnowStorm.
     */
    public static void games(WebConnection webConnection) {
        var template = webConnection.template("games");
        webConnection.session().set("page", "games");
        appendHighscores(template, 1, 1);
        template.render();
    }

    /**
     * /habblet/personalhighscores (gameId 1 BattleBall, 2 SnowStorm; pageNumber): the high score list.
     */
    public static void highscores(WebConnection webConnection) {
        var template = webConnection.template("habblet/personalhighscores");
        appendHighscores(template, HomeUtil.intParam(webConnection, "gameId"), Math.max(1, HomeUtil.intParam(webConnection, "pageNumber")));
        template.render();
    }

    private static void appendHighscores(Template template, int gameId, int page) {
        if (gameId != 2) {
            gameId = 1;
        }

        page = Math.min(page, 1000);
        String column = gameId == 2 ? "snowstorm_points" : "battleball_points";
        int offset = (page - 1) * HIGHSCORES_PAGE_SIZE;
        var scores = AccountDao.getHighscores(column, HIGHSCORES_PAGE_SIZE + 1, offset);

        for (int i = 0; i < scores.size(); i++) {
            scores.get(i).put("position", offset + i + 1);
        }

        template.set("hasNextPage", scores.size() > HIGHSCORES_PAGE_SIZE);
        template.set("scoreEntries", scores.subList(0, Math.min(scores.size(), HIGHSCORES_PAGE_SIZE)));
        template.set("gameId", gameId);
        template.set("pageNumber", page);
    }

    /**
     * /help and /help/*: the FAQ.
     */
    public static void faq(WebConnection webConnection) {
        webConnection.template("faq").render();
    }

    /**
     * /tag (tag cloud), /tag/{tag} and /tag/search?tag=: users and groups with this tag.
     */
    public static void tag(WebConnection webConnection) {
        String tag = webConnection.get().getString("tag");
        String path = webConnection.request().uri().split("\\?")[0];

        if ((tag == null || tag.isEmpty()) && path.startsWith("/tag/") && !path.equals("/tag/search")) {
            try {
                tag = URLDecoder.decode(path.substring("/tag/".length()), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                tag = ""; // broken %-escape
            }
        }

        tag = normaliseTag(tag);

        var template = webConnection.template("tag");
        webConnection.session().set("page", "community");
        template.set("tag", tag);
        template.set("tagCloud", CommunityDao.getTagCloud(20));

        if (!tag.isEmpty()) {
            template.set("tagUsers", AccountDao.searchUserTags(tag));
            template.set("tagGroups", AccountDao.searchGroupTags(tag));
        }

        template.render();
    }

    /**
     * POST /habblet/ajax/tagfight (tag1, tag2): which tag more users have.
     */
    public static void tagFight(WebConnection webConnection) {
        String first = normaliseTag(webConnection.post().getString("tag1"));
        String second = normaliseTag(webConnection.post().getString("tag2"));
        int firstCount = first.isEmpty() ? 0 : AccountDao.countTag(first);
        int secondCount = second.isEmpty() ? 0 : AccountDao.countTag(second);

        var template = webConnection.template("habblet/tagFightResult");
        template.set("result", firstCount == secondCount ? "Tie!" : "The winner is:");
        template.set("resultTag1", first);
        template.set("resultTag2", second);
        template.set("resultHits1", firstCount);
        template.set("resultHits2", secondCount);
        template.set("tagFightImage", firstCount == secondCount ? 0 : secondCount > firstCount ? 1 : 2);
        template.render();
    }

    private static String normaliseTag(String tag) {
        tag = tag == null ? "" : tag.trim().toLowerCase();
        return tag.length() > MAX_TAG_LENGTH ? tag.substring(0, MAX_TAG_LENGTH) : tag;
    }
}
