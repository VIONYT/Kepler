package org.alexdev.http.kepler.controllers.groups;

import org.alexdev.duckhttpd.response.ResponseBuilder;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.dao.ForumDao;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.game.groups.CmsGroup;
import org.alexdev.http.kepler.game.groups.DiscussionReply;
import org.alexdev.http.kepler.game.groups.DiscussionTopic;
import org.alexdev.http.kepler.util.GroupUtil;
import org.alexdev.http.kepler.util.HomeUtil;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.game.groups.GroupMember;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Group discussion forums. Reading: public forums for everyone, private ones for members. New threads follow the
 * group's forum permission (everyone / members / admins). Moderators (group owner and admins, site staff) can stick,
 * close, rename and delete threads and delete posts; authors can edit and delete their own posts while the thread is open.
 */
public class DiscussionController {
    public static final int TITLE_LENGTH = 32;
    public static final int MESSAGE_LENGTH = 5000;
    private static final String CAPTCHA_TEXT = "captcha-text";
    private static final String DENIED = "View forums denied. Please check that you are logged in and have the appropriate rights "
            + "to view the forums. If you are logged in and still can't view the forums, the group may be private. If so, you "
            + "need to join the group in order to view the forums.";

    // Pages

    /**
     * /groups/{group}/discussions[/page/{n}]: the thread list.
     */
    public static void topics(WebConnection webConnection, CmsGroup group, int page) {
        var template = webConnection.template("groups/view_discussions");
        PlayerDetails viewer = (PlayerDetails) template.get("playerDetails");
        GroupMember member = GroupController.appendGroup(template, group, viewer);
        boolean canView = group.canViewForum(member);

        int perPage = Math.max(1, GameConfiguration.getInstance().getInteger("discussions.per.page"));
        int pages = canView ? Math.max(1, (ForumDao.countTopics(group.getId()) + perPage - 1) / perPage) : 1;
        page = Math.min(page, pages);

        List<DiscussionTopic> topics = canView ? ForumDao.getTopics(group.getId(), page, perPage, viewer == null ? 0 : viewer.getId()) : List.of();

        if (useWordfilter(viewer)) {
            topics.forEach(DiscussionTopic::applyWordfilter);
        }

        template.set("canViewForum", canView);
        template.set("canPostForum", viewer != null && group.canPostTopic(member));
        template.set("discussionTopics", topics);
        setPages(template, page, pages);
        template.render();
    }

    /**
     * /groups/{group}/discussions/{topic}/id[/page/{n}]: the posts of a thread. Views count once per session.
     */
    public static void topic(WebConnection webConnection, CmsGroup group, int topicId, int page) {
        var template = webConnection.template("groups/discussion");
        PlayerDetails viewer = (PlayerDetails) template.get("playerDetails");
        DiscussionTopic topic = ForumDao.getTopic(group.getId(), topicId, viewer == null ? 0 : viewer.getId());

        if (topic == null) {
            GroupController.notFound(webConnection);
            return;
        }

        if (group.canViewForum(viewer == null ? null : group.getMember(viewer.getId())) && !webConnection.session().contains("forum-viewed-" + topicId)) {
            webConnection.session().set("forum-viewed-" + topicId, true);
            ForumDao.incrementViews(topicId);
        }

        appendTopic(template, group, topic, viewer, page);
        template.render();
    }

    /**
     * The posts of a thread (full page and the AJAX answers of the post actions).
     */
    private static void appendTopic(Template template, CmsGroup group, DiscussionTopic topic, PlayerDetails viewer, int page) {
        GroupMember member = GroupController.appendGroup(template, group, viewer);
        boolean canView = group.canViewForum(member);
        boolean moderator = isModerator(member, viewer);

        template.set("hasMessage", !canView);
        template.set("canViewForum", canView);
        template.set("canReplyForum", viewer != null && canView && (topic.isOpen() || moderator));
        template.set("hasTopicAdmin", moderator);

        if (!canView) {
            template.set("message", DENIED);
            return;
        }

        int pages = Math.max(1, (ForumDao.countReplies(topic.getId()) + DiscussionTopic.getRepliesPerPage() - 1) / DiscussionTopic.getRepliesPerPage());
        page = Math.min(Math.max(1, page), pages);

        List<DiscussionReply> replies = ForumDao.getReplies(topic.getId(), page, DiscussionTopic.getRepliesPerPage(), viewer == null ? 0 : viewer.getId());

        if (viewer != null) {
            List<DiscussionReply> unread = replies.stream().filter(DiscussionReply::isNew).toList();

            if (!unread.isEmpty()) {
                ForumDao.markRead(viewer.getId(), unread);
            }
        }

        if (useWordfilter(viewer)) {
            topic.applyWordfilter();
            replies.forEach(DiscussionReply::applyWordfilter);
        }

        template.set("firstReply", ForumDao.getFirstReplyId(topic.getId()));
        template.set("replyList", replies);
        template.set("discussionId", topic.getId());
        template.set("discussionTopic", topic);
        setPages(template, page, pages);
    }

    // Actions (/discussions/actions/...)

    /**
     * Keeps the session alive while writing a post.
     */
    public static void pingSession(WebConnection webConnection) {
        if (HomeUtil.getUser(webConnection) == null) {
            return;
        }

        var response = ResponseBuilder.create("");
        response.headers().set("X-JSON", "{\"privilegeLevel\":\"1\"}");
        webConnection.send(response);
    }

    /**
     * The form for a new thread.
     */
    public static void newTopic(WebConnection webConnection) {
        if (HomeUtil.getUser(webConnection) != null) {
            webConnection.template("groups/discussions/newpost").render();
        }
    }

    /**
     * POST groupId, topicName, message, captcha: start a thread. Answers the URL of the new thread.
     */
    public static void saveTopic(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : GroupUtil.getGroup(webConnection);

        if (group == null) {
            return;
        }

        if (!group.canPostTopic(group.getMember(user.getId()))) {
            error(webConnection, "You don't have the rights to start a thread in this forum.");
            return;
        }

        String title = title(SessionUtil.getRawPost(webConnection, "topicName"));
        String message = message(SessionUtil.getRawPost(webConnection, "message"));

        if (title.isEmpty() || message.isEmpty()) {
            error(webConnection, "Please supply a valid message.");
            return;
        }

        if (!checkCaptcha(webConnection) || isFlood(webConnection, user, message)) {
            return;
        }

        int topicId = ForumDao.createTopic(group.getId(), user.getId(), title, message);

        if (topicId == 0) {
            error(webConnection, "Please supply a valid message.");
            return;
        }

        webConnection.send(group.generateClickLink() + "/discussions/" + topicId + "/id");
    }

    /**
     * POST groupId, topicId, message, captcha: reply to a thread; answers the last page.
     */
    public static void savePost(WebConnection webConnection) {
        Context context = getContext(webConnection);

        if (context == null) {
            return;
        }

        if (!context.canView() || (!context.topic().isOpen() && !context.moderator())) {
            error(webConnection, "You can't reply to this thread.");
            return;
        }

        String message = message(SessionUtil.getRawPost(webConnection, "message"));

        if (message.isEmpty()) {
            error(webConnection, "Please supply a valid message.");
            return;
        }

        if (!checkCaptcha(webConnection) || isFlood(webConnection, context.user(), message)) {
            return;
        }

        ForumDao.createReply(context.topic().getId(), context.user().getId(), message);
        render(webConnection, context, Integer.MAX_VALUE);
    }

    /**
     * POST groupId, topicId, postId, message, page, captcha: the author edits a post of an open thread.
     */
    public static void updatePost(WebConnection webConnection) {
        Context context = getContext(webConnection);
        DiscussionReply reply = context == null ? null : ForumDao.getReply(context.topic().getId(), HomeUtil.intParam(webConnection, "postId"));

        if (reply == null || !context.canView() || !context.topic().isOpen() || reply.isDeleted() || reply.getUserId() != context.user().getId()) {
            webConnection.send("");
            return;
        }

        String message = message(SessionUtil.getRawPost(webConnection, "message"));

        if (message.isEmpty()) {
            error(webConnection, "Please supply a valid message.");
            return;
        }

        if (!checkCaptcha(webConnection)) {
            return;
        }

        ForumDao.editReply(reply.getId(), message, true);
        render(webConnection, context, HomeUtil.intParam(webConnection, "page"));
    }

    /**
     * POST groupId, topicId, postId, page: authors hide their own posts ([Post deleted]) while the thread is open,
     * moderators delete posts. The first post of a thread is only hidden (delete the thread instead).
     */
    public static void deletePost(WebConnection webConnection) {
        Context context = getContext(webConnection);
        DiscussionReply reply = context == null ? null : ForumDao.getReply(context.topic().getId(), HomeUtil.intParam(webConnection, "postId"));

        if (reply == null || !context.canView()) {
            webConnection.send("");
            return;
        }

        boolean author = reply.getUserId() == context.user().getId() && context.topic().isOpen();

        if (!context.moderator() && !author) {
            webConnection.send("");
            return;
        }

        if (context.moderator() && reply.getId() != ForumDao.getFirstReplyId(context.topic().getId())) {
            ForumDao.deleteReply(reply.getId());
        } else {
            ForumDao.markDeleted(reply.getId());
        }

        render(webConnection, context, HomeUtil.intParam(webConnection, "page"));
    }

    /**
     * POST groupId, topicId: the thread settings dialog (moderators).
     */
    public static void openTopicSettings(WebConnection webConnection) {
        Context context = getModeratorContext(webConnection);

        if (context == null) {
            return;
        }

        var template = webConnection.template("groups/discussions/opentopicsettings");
        template.set("topic", context.topic());
        template.render();
    }

    public static void confirmDeleteTopic(WebConnection webConnection) {
        if (HomeUtil.getUser(webConnection) != null) {
            webConnection.template("groups/discussions/confirm_delete_topic").render();
        }
    }

    /**
     * POST groupId, topicId: delete a thread with all posts (moderators).
     */
    public static void deleteTopic(WebConnection webConnection) {
        Context context = getModeratorContext(webConnection);

        if (context == null) {
            return;
        }

        ForumDao.deleteTopic(context.topic().getId());
        webConnection.send("SUCCESS");
    }

    /**
     * POST groupId, topicId, topicName, topicClosed, topicSticky, page: rename, close/open and stick a thread (moderators).
     */
    public static void saveTopicSettings(WebConnection webConnection) {
        Context context = getModeratorContext(webConnection);

        if (context == null) {
            return;
        }

        DiscussionTopic topic = context.topic();
        String title = title(SessionUtil.getRawPost(webConnection, "topicName"));

        if (!title.isEmpty()) {
            topic.setTopicTitle(title);
        }

        topic.setOpen(HomeUtil.intParam(webConnection, "topicClosed") == 0);
        topic.setStickied(HomeUtil.intParam(webConnection, "topicSticky") == 1);
        ForumDao.saveTopic(topic);

        render(webConnection, context, HomeUtil.intParam(webConnection, "page"));
    }

    /**
     * POST topicName, message: preview of a new thread.
     */
    public static void previewTopic(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);

        if (user == null) {
            return;
        }

        var template = webConnection.template("groups/discussions/previewtopic");
        template.set("topicName", title(SessionUtil.getRawPost(webConnection, "topicName")));
        template.set("topicMessage", DiscussionReply.format(message(SessionUtil.getRawPost(webConnection, "message"))));
        appendPreview(template, user);
        template.render();
    }

    /**
     * POST groupId, topicId, message: preview of a reply.
     */
    public static void previewPost(WebConnection webConnection) {
        Context context = getContext(webConnection);

        if (context == null) {
            return;
        }

        if (!context.canView()) {
            webConnection.send("");
            return;
        }

        var template = webConnection.template("groups/discussions/previewpost");
        template.set("postName", "RE: " + context.topic().getTopicTitle());
        template.set("postMessage", DiscussionReply.format(message(SessionUtil.getRawPost(webConnection, "message"))));
        appendPreview(template, context.user());
        template.render();
    }

    private static void appendPreview(Template template, PlayerDetails user) {
        LocalDateTime now = LocalDateTime.now();
        CmsGroup favourite = user.getFavouriteGroupId() > 0 ? GroupsDao.get(user.getFavouriteGroupId()) : null;
        boolean hasGroup = favourite != null && favourite.isMember(user.getId()) && !favourite.getBadge().isEmpty();

        template.set("previewDay", now.format(DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.ENGLISH)));
        template.set("previewTime", now.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)));
        template.set("userReplies", ForumDao.countUserReplies(user.getId()));
        template.set("hasBadge", user.getShowBadge() && user.getCurrentBadge() != null && !user.getCurrentBadge().isEmpty());
        template.set("badge", user.getCurrentBadge() == null ? "" : user.getCurrentBadge().replaceAll("[^a-zA-Z0-9_]", ""));
        template.set("hasGroup", hasGroup);
        template.set("groupId", hasGroup ? favourite.getId() : 0);
        template.set("groupBadge", hasGroup ? favourite.getBadge() : "");
    }

    // Helpers

    private record Context(PlayerDetails user, CmsGroup group, DiscussionTopic topic, GroupMember member, boolean moderator) {
        boolean canView() {
            return this.group.canViewForum(this.member);
        }
    }

    /**
     * POST user, groupId and topicId of the thread (it must belong to the group), or null (an empty answer was sent).
     */
    private static Context getContext(WebConnection webConnection) {
        PlayerDetails user = HomeUtil.getPostUser(webConnection);
        CmsGroup group = user == null ? null : GroupUtil.getGroup(webConnection);
        DiscussionTopic topic = group == null ? null : ForumDao.getTopic(group.getId(), HomeUtil.intParam(webConnection, "topicId"), user.getId());

        if (user != null && topic == null) {
            webConnection.send("");
        }

        if (topic == null) {
            return null;
        }

        GroupMember member = group.getMember(user.getId());
        return new Context(user, group, topic, member, isModerator(member, user));
    }

    private static Context getModeratorContext(WebConnection webConnection) {
        Context context = getContext(webConnection);

        if (context != null && !context.moderator()) {
            webConnection.send("");
            return null;
        }

        return context;
    }

    private static boolean isModerator(GroupMember member, PlayerDetails user) {
        return CmsGroup.isAdmin(member) || (user != null && HomeUtil.isStaff(user));
    }

    /**
     * The posts of the thread after an action (groups/discussion_replies), with the current state of the thread.
     */
    private static void render(WebConnection webConnection, Context context, int page) {
        DiscussionTopic topic = ForumDao.getTopic(context.group().getId(), context.topic().getId(), context.user().getId());

        if (topic == null) {
            webConnection.send("");
            return;
        }

        var template = webConnection.template("groups/discussion_replies");
        appendTopic(template, context.group(), topic, context.user(), page);
        template.render();
    }

    private static void error(WebConnection webConnection, String message) {
        var template = webConnection.template("groups/discussion_replies");
        template.set("hasMessage", true);
        template.set("message", message);
        template.render();
    }

    /**
     * The captcha (if registration.captcha): one try per image, the code is cleared before it is compared.
     *
     * @return true, if it matched (or is off); otherwise the captcha error was sent
     */
    private static boolean checkCaptcha(WebConnection webConnection) {
        if (!GameConfiguration.getInstance().getBoolean("registration.captcha")) {
            return true;
        }

        String captcha = webConnection.session().getString(CAPTCHA_TEXT);
        webConnection.session().set(CAPTCHA_TEXT, "");

        if (captcha != null && !captcha.isEmpty() && captcha.equalsIgnoreCase(HomeUtil.param(webConnection, "captcha").trim())) {
            return true;
        }

        var response = ResponseBuilder.create("");
        response.headers().set("X-JSON", "{\"captchaError\":\"true\"}");
        webConnection.send(response);
        return false;
    }

    /**
     * The same text as the user's last post is refused.
     */
    private static boolean isFlood(WebConnection webConnection, PlayerDetails user, String message) {
        if (message.equals(ForumDao.getLastMessage(user.getId()))) {
            error(webConnection, "Do not spam the forums");
            return true;
        }

        return false;
    }

    private static boolean useWordfilter(PlayerDetails viewer) {
        return viewer == null || viewer.isWordFilterEnabled();
    }

    private static String title(String title) {
        title = title.replaceAll("[\\x00-\\x1F\\x7F]", " ").trim();
        return title.length() > TITLE_LENGTH ? title.substring(0, TITLE_LENGTH).trim() : title;
    }

    private static String message(String message) {
        message = message.replaceAll("[\\x00-\\x09\\x0B\\x0C\\x0E-\\x1F\\x7F]", "").trim();
        return message.length() > MESSAGE_LENGTH ? message.substring(0, MESSAGE_LENGTH) : message;
    }

    /**
     * previousPage1-5 / nextPage1-5 (-1 = no link), currentPage and pages for the page links.
     */
    private static void setPages(Template template, int page, int pages) {
        for (int i = 1; i <= 5; i++) {
            template.set("previousPage" + i, page - i >= 1 ? page - i : -1);
            template.set("nextPage" + i, page + i <= pages ? page + i : -1);
        }

        template.set("currentPage", page);
        template.set("pages", pages);
    }
}
