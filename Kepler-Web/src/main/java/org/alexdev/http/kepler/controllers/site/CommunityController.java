package org.alexdev.http.kepler.controllers.site;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.CommunityDao;
import org.alexdev.http.kepler.dao.ForumDao;
import org.alexdev.http.kepler.dao.NewsDao;
import org.alexdev.http.kepler.game.groups.DiscussionTopic;
import org.alexdev.kepler.game.player.PlayerDetails;

import java.util.List;

public class CommunityController {
    private static final int ROOMS = 5;
    private static final int TOPICS = 10;
    private static final int HOT_GROUPS = 10;

    /**
     * Community page (also for guests): recommended rooms, recent forum topics, random users, news and the tag cloud.
     */
    public static void community(WebConnection webConnection) {
        var template = webConnection.template("community");
        PlayerDetails viewer = (PlayerDetails) template.get("playerDetails");
        int viewerId = viewer == null ? 0 : viewer.getId();

        var rooms = CommunityDao.getRecommendedRooms(ROOMS * 2);
        template.set("recommendedRooms", rooms.subList(0, Math.min(ROOMS, rooms.size())));
        template.set("hiddenRecommendedRooms", rooms.subList(Math.min(ROOMS, rooms.size()), rooms.size()));

        List<DiscussionTopic> topics = ForumDao.getRecentTopics(TOPICS, 0, viewerId);
        List<DiscussionTopic> hiddenTopics = ForumDao.getRecentTopics(TOPICS, TOPICS, viewerId);

        // same rule as the group forums: guests and users with the filter on see filtered titles
        if (viewer == null || viewer.isWordFilterEnabled()) {
            topics.forEach(DiscussionTopic::applyWordfilter);
            hiddenTopics.forEach(DiscussionTopic::applyWordfilter);
        }

        template.set("recentTopics", topics);
        template.set("recentHiddenTopics", hiddenTopics);
        template.set("randomHabbos", CommunityDao.getRandomHabbos(18));
        template.set("tagCloud", CommunityDao.getTagCloud(10));
        template.set("articles", NewsDao.getArticles(NewsController.canSeeDrafts(viewer), 0, 5));

        webConnection.session().set("page", "community");
        template.render();
    }

    /**
     * Tab contents the Havana JS loads on click (a.tab-ajax): h120 = top rated rooms, h122 = hot groups.
     * Unknown ids give an empty body.
     */
    public static void habbletProxy(WebConnection webConnection) {
        String hid = webConnection.get().contains("hid") ? webConnection.get().getString("hid") : "";

        switch (hid) {
            case "h120" -> {
                var template = webConnection.template("habblet/showMoreRooms");
                var rooms = CommunityDao.getTopRatedRooms(ROOMS * 2);
                template.set("highestRatedRooms", rooms.subList(0, Math.min(ROOMS, rooms.size())));
                template.set("highestHiddenRatedRooms", rooms.subList(Math.min(ROOMS, rooms.size()), rooms.size()));
                template.render();
            }
            case "h122" -> {
                var template = webConnection.template("habblet/community_hot_groups");
                template.set("hotGroups", CommunityDao.getHotGroups(HOT_GROUPS, 0));
                template.set("hotHiddenGroups", CommunityDao.getHotGroups(HOT_GROUPS, HOT_GROUPS));
                template.render();
            }
            default -> webConnection.send("");
        }
    }
}
