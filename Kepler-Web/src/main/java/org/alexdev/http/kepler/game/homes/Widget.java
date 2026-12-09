package org.alexdev.http.kepler.game.homes;

import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.duckhttpd.template.Template;
import org.alexdev.http.kepler.dao.GroupsDao;
import org.alexdev.http.kepler.dao.GuestbookDao;
import org.alexdev.http.kepler.dao.HomesDao;
import org.alexdev.http.kepler.game.groups.CmsGroup;
import org.alexdev.http.kepler.game.groups.GroupMemberEntry;
import org.alexdev.http.kepler.game.stickers.StickerManager;
import org.alexdev.http.kepler.game.stickers.StickerProduct;
import org.alexdev.http.kepler.game.stickers.StickerType;
import org.alexdev.http.kepler.util.BBCode;
import org.alexdev.http.kepler.util.HtmlUtil;
import org.alexdev.kepler.dao.mysql.BadgeDao;
import org.alexdev.kepler.dao.mysql.GroupDao;
import org.alexdev.kepler.dao.mysql.MessengerDao;
import org.alexdev.kepler.dao.mysql.RoomDao;
import org.alexdev.kepler.dao.mysql.TagDao;
import org.alexdev.kepler.game.groups.Group;
import org.alexdev.kepler.game.messenger.MessengerUser;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.room.Room;
import org.alexdev.kepler.game.wordfilter.WordfilterManager;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * A sticker, note, background or widget a user owns (cms_stickers). Placed items are shown on the user's home,
 * the rest is the inventory. Items with a group id belong to a group page: group widgets (user id 0) and stickers or
 * notes a group admin placed there. The getters below are used by the widget templates.
 */
public class Widget {
    public static final int FRIENDS_PER_PAGE = 32;
    public static final int BADGES_PER_PAGE = 16;
    public static final int MEMBERS_PER_PAGE = 16;

    private final int id;
    private final int userId;
    private int x;
    private int y;
    private int z;
    private final int stickerId;
    private int skinId;
    private final String text;
    private boolean isPlaced;
    private String extraData;
    private int amount = 1;
    private int groupId;

    // loaded once per render (the templates ask several times)
    private Map<Integer, Integer> ratings;
    private Map<Integer, MessengerUser> friends;
    private List<String> badges;

    public Widget(int id, int userId, int x, int y, int z, int stickerId, int skinId, String text, boolean isPlaced, String extraData) {
        this.id = id;
        this.userId = userId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.stickerId = stickerId;
        this.skinId = skinId;
        this.text = text;
        this.isPlaced = isPlaced;
        this.extraData = extraData;
    }

    /**
     * Template of this item (widget/note/sticker) for the ajax responses of the edit mode.
     *
     * @param webConnection the connection
     * @param owner the home owner (the logged in user in edit mode)
     * @return the template with sticker, user and editMode set
     */
    public Template template(WebConnection webConnection, PlayerDetails owner) {
        Template tpl = webConnection.template(this.getTemplateName());
        tpl.set("editMode", true);
        tpl.set("sticker", this);
        tpl.set("user", owner);
        tpl.set("profile", HomesDao.getProfile(owner.getId()));
        return tpl;
    }

    /**
     * The template file of this item (also used by home.tpl).
     */
    public String getTemplateName() {
        StickerProduct product = this.getProduct();
        String data = product == null ? "" : product.getData().toLowerCase();

        return switch (data) {
            case "stickienote" -> "homes/widget/note";
            case "profilewidget" -> "homes/widget/profile_widget";
            case "guestbookwidget" -> "homes/widget/guestbook_widget";
            case "roomswidget" -> "homes/widget/rooms_widget";
            case "highscoreswidget" -> "homes/widget/highscores_widget";
            case "badgeswidget" -> "homes/widget/badges_widget";
            case "friendswidget" -> "homes/widget/friends_widget";
            case "ratingwidget" -> "homes/widget/rating_widget";
            case "groupinfowidget" -> "homes/widget/group_info_widget";
            case "memberwidget" -> "homes/widget/member_widget";
            default -> "homes/widget/sticker";
        };
    }

    public boolean isType(StickerType type) {
        StickerProduct product = this.getProduct();
        return product != null && product.getType() == type;
    }

    public boolean isWidget(String data) {
        return (this.isType(StickerType.HOME_WIDGET) || this.isType(StickerType.GROUP_WIDGET)) && this.getProduct().getData().equalsIgnoreCase(data);
    }

    // Badges widget: all badges of the owner, 16 per page

    // Number: Pebble passes template literals as Long, controllers as Integer, and only matches the exact boxed type
    public List<String> getBadges(Number page) {
        List<String> badges = this.getAllBadges();
        int from = Math.min(badges.size(), (Math.max(1, page.intValue()) - 1) * BADGES_PER_PAGE);
        return badges.subList(from, Math.min(badges.size(), from + BADGES_PER_PAGE));
    }

    public int getBadgePages() {
        return pages(this.getAllBadges().size(), BADGES_PER_PAGE);
    }

    private List<String> getAllBadges() {
        if (this.badges == null) {
            this.badges = BadgeDao.getBadges(this.userId);
        }

        return this.badges;
    }

    // Friends widget: friends of the owner sorted by name, optional name search, 32 per page

    public List<MessengerUser> getFriends(String search, Number page) {
        List<MessengerUser> friends = this.searchFriends(search);
        int from = Math.min(friends.size(), (Math.max(1, page.intValue()) - 1) * FRIENDS_PER_PAGE);
        return friends.subList(from, Math.min(friends.size(), from + FRIENDS_PER_PAGE));
    }

    public int getFriendsPages(String search) {
        return pages(this.searchFriends(search).size(), FRIENDS_PER_PAGE);
    }

    public int getFriendsAmount() {
        return this.getFriendMap().size();
    }

    private List<MessengerUser> searchFriends(String search) {
        String query = search == null ? "" : search.trim().toLowerCase();
        return this.getFriendMap().values().stream()
                .filter(friend -> friend.getUsername().toLowerCase().contains(query))
                .sorted(Comparator.comparing(friend -> friend.getUsername().toLowerCase())).toList();
    }

    private Map<Integer, MessengerUser> getFriendMap() {
        if (this.friends == null) {
            this.friends = MessengerDao.getFriends(this.userId);
        }

        return this.friends;
    }

    private static int pages(int amount, int perPage) {
        return Math.max(1, (amount + perPage - 1) / perPage);
    }

    // Profile widget: tags (users_tags, managed by the database/CMS) and the favourite group

    public List<String> getTags() {
        return TagDao.getUserTags(this.userId);
    }

    public Group getFavouriteGroup(PlayerDetails owner) {
        return GroupDao.getJoinedGroups(this.userId).stream().filter(group -> group.getId() == owner.getFavouriteGroupId()).findFirst().orElse(null);
    }

    // Guestbook widget: extra_data "private" = only the owner and friends (group: members) may post

    public String getGuestbookState() {
        return "private".equalsIgnoreCase(this.extraData) ? "private" : "public";
    }

    public boolean isPostingAllowed(int userId) {
        if (this.groupId > 0) {
            CmsGroup group = GroupsDao.get(this.groupId);
            return group != null && ("public".equals(this.getGuestbookState()) || group.isMember(userId));
        }

        return "public".equals(this.getGuestbookState()) || userId == this.userId
                || this.getFriendMap().containsKey(userId);
    }

    /**
     * Whether the user may delete every entry and switch the guestbook (home owner, group owner/admins).
     */
    public boolean isGuestbookAdmin(int userId) {
        if (this.groupId > 0) {
            CmsGroup group = GroupsDao.get(this.groupId);
            return group != null && group.hasAdministrator(userId);
        }

        return userId == this.userId;
    }

    /**
     * Entries of the owner's (or group's) guestbook, newest first. The wordfilter is applied for guests and viewers who have it on.
     */
    public List<GuestbookEntry> getGuestbookEntries(PlayerDetails viewer) {
        List<GuestbookEntry> entries = GuestbookDao.getEntries(this.groupId > 0 ? 0 : this.userId, this.groupId);

        if (viewer == null || viewer.isWordFilterEnabled()) {
            entries.forEach(GuestbookEntry::applyWordfilter);
        }

        return entries;
    }

    // Member widget of group pages: members with the owner, 16 per page, optional name search

    public List<GroupMemberEntry> getMembers(String search, Number page) {
        CmsGroup group = GroupsDao.get(this.groupId);
        return group == null ? List.of() : GroupsDao.getMembers(group, false, search, page.intValue(), MEMBERS_PER_PAGE);
    }

    public List<GroupMemberEntry> getFirstMembersList() {
        return this.getMembers("", 1);
    }

    public int getMembersAmount() {
        return this.countMembers("");
    }

    public int countMembers(String search) {
        CmsGroup group = GroupsDao.get(this.groupId);
        return group == null ? 0 : GroupsDao.countMembers(group, false, search);
    }

    public int getMembersPages() {
        return pages(this.getMembersAmount(), MEMBERS_PER_PAGE);
    }

    // Rooms widget: rooms of the owner, without rooms hidden by staff

    public List<Room> getOwnerRooms() {
        return RoomDao.getRoomsByUserId(this.userId).stream().filter(room -> !room.getData().isHidden()).toList();
    }

    // Rating widget (homes_ratings, 1-5 stars, one vote per user)

    public boolean hasRated(int userId) {
        return this.getRatings().containsKey(userId);
    }

    public int getAverageRating() {
        return (int) this.getRatings().values().stream().mapToInt(Integer::intValue).average().orElse(0);
    }

    public int getRatingPixels() {
        return Math.max(1, this.getAverageRating()) * 150 / 5;
    }

    public int getVoteCount() {
        return this.getRatings().size();
    }

    public int getHighVoteCount() {
        return (int) this.getRatings().values().stream().filter(rating -> rating >= 4).count();
    }

    private Map<Integer, Integer> getRatings() {
        if (this.ratings == null) {
            this.ratings = HomesDao.getRatings(this.userId);
        }

        return this.ratings;
    }

    /**
     * Note text as safe HTML (escaped + BBCode), print with | raw. The wordfilter is always applied (notes are public).
     */
    public String getFormattedText() {
        return BBCode.format(HtmlUtil.escape(BBCode.normalise(WordfilterManager.filterSentence(this.text))), false);
    }

    public StickerProduct getProduct() {
        return StickerManager.getProduct(this.stickerId);
    }

    public String getSkin() {
        return StickerManager.getSkin(this.skinId);
    }

    public int getId() {
        return id;
    }

    public int getUserId() {
        return userId;
    }

    public int getGroupId() {
        return groupId;
    }

    public void setGroupId(int groupId) {
        this.groupId = groupId;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public void setPosition(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public int getStickerId() {
        return stickerId;
    }

    public int getSkinId() {
        return skinId;
    }

    public void setSkinId(int skinId) {
        this.skinId = skinId;
    }

    public String getText() {
        return text;
    }

    public boolean isPlaced() {
        return isPlaced;
    }

    public void setPlaced(boolean placed) {
        this.isPlaced = placed;
    }

    public String getExtraData() {
        return extraData;
    }

    public void setExtraData(String extraData) {
        this.extraData = extraData;
    }

    public int getAmount() {
        return amount;
    }

    public void setAmount(int amount) {
        this.amount = amount;
    }

    /**
     * Group inventory items of the same product (shown once with "x amount"), newest first.
     */
    public static List<Widget> stack(List<Widget> widgets) {
        Map<Integer, Widget> stacked = new java.util.LinkedHashMap<>();

        widgets.stream().sorted(Comparator.comparingInt(Widget::getId).reversed()).forEach(widget ->
                stacked.merge(widget.getStickerId(), widget, (first, other) -> { first.setAmount(first.getAmount() + 1); return first; }));

        return List.copyOf(stacked.values());
    }
}
