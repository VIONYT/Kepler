<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Transitional//EN"
        "http://www.w3.org/TR/xhtml1/DTD/xhtml1-transitional.dtd">
<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="en" lang="en">
<head>
	<meta http-equiv="content-type" content="text/html" />
	<title>{{ site.siteName }}: Home </title>

<script type="text/javascript">
var andSoItBegins = (new Date()).getTime();
</script>
    <link rel="shortcut icon" href="{{ site.staticContentPath }}/web-gallery/v2/favicon.ico" type="image/vnd.microsoft.icon" />
    <link rel="alternate" type="application/rss+xml" title="{{ site.siteName }}: RSS" href="{{ site.sitePath }}/articles/rss.xml" />
<script src="{{ site.staticContentPath }}/web-gallery/static/js/libs2.js" type="text/javascript"></script>
<script src="{{ site.staticContentPath }}/web-gallery/static/js/visual.js" type="text/javascript"></script>
<script src="{{ site.staticContentPath }}/web-gallery/static/js/libs.js" type="text/javascript"></script>
<script src="{{ site.staticContentPath }}/web-gallery/static/js/common.js" type="text/javascript"></script>
<script src="{{ site.staticContentPath }}/web-gallery/static/js/fullcontent.js" type="text/javascript"></script>
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/style.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/buttons.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/boxes.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/tooltips.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/styles/local/com.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/welcome.css" type="text/css" />

<script src="{{ site.staticContentPath }}/web-gallery/js/local/com.js" type="text/javascript"></script>

<script type="text/javascript">
document.habboLoggedIn = {{ session.loggedIn }};
var habboName = "{{ session.loggedIn ? playerDetails.getName() : "" }}";
var ad_keywords = "";
var habboReqPath = "{{ site.sitePath }}";
var habboStaticFilePath = "{{ site.staticContentPath }}/web-gallery";
var habboImagerUrl = "{{ site.staticContentPath }}/habbo-imaging/";
var habboPartner = "";
window.name = "habboMain";
if (typeof HabboClient != "undefined") { HabboClient.windowName = "client"; }

</script>

<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/personal.css" type="text/css" />
<script src="{{ site.staticContentPath }}/web-gallery/static/js/habboclub.js" type="text/javascript"></script>	
							
								<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/minimail.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/styles/myhabbo/control.textarea.css" type="text/css" />
<script src="{{ site.staticContentPath }}/web-gallery/static/js/minimail.js" type="text/javascript"></script>


<meta name="description" content="Join the world's largest virtual hangout where you can meet and make friends. Design your own rooms, collect cool furniture, throw parties and so much more! Create your FREE {{ site.siteName }} today!" />
<meta name="keywords" content="{{ site.siteName }}, virtual, world, join, groups, forums, play, games, online, friends, teens, collecting, social network, create, collect, connect, furniture, virtual, goods, sharing, badges, social, networking, hangout, safe, music, celebrity, celebrity visits, cele" />

<!--[if IE 8]>
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/ie8.css" type="text/css" />
<![endif]-->
<!--[if lt IE 8]>
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/ie.css" type="text/css" />
<![endif]-->
<!--[if lt IE 7]>
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/ie6.css" type="text/css" />
<script src="{{ site.staticContentPath }}/web-gallery/static/js/pngfix.js" type="text/javascript"></script>
<script type="text/javascript">
try { document.execCommand('BackgroundImageCache', false, true); } catch(e) {}
</script>

<style type="text/css">
body { behavior: url({{ site.staticContentPath }}/web-gallery/js/csshover.htc); }
</style>
<![endif]-->
<meta name="build" content="HavanaWeb" />
</head>

{% if session.loggedIn == false %}
<body id="home" class="anonymous ">
{% else %}
<body id="home" class=" ">
{% endif %}

{% include "base/header.tpl" %}

<div id="content-container">
{% set meTab = "home" %}
{% include "base/me_navi.tpl" %}

<div id="container">
	<div id="content">
		<div id="column1" class="column">
				<div class="habblet-container ">
						<div id="new-personal-info" style="background-image:url({{ site.staticContentPath }}/web-gallery/v2/images/personal_info/hotel_views/htlview_br.png)" />

	{% if site.serverOnline %}
    <div class="enter-hotel-btn">
        <div class="open enter-btn">
            <a href="{{ site.sitePath }}/client" target="client" onclick="HabboClient.openOrFocus(this); return false;">Enter {{ site.siteName }}<i></i></a>
            <b></b>
        </div>
    </div>
	{% else %}
	<div class="enter-hotel-btn">
		<div class="closed enter-btn">
			<span>{{ site.siteName }} is offline</span>
			<b></b>
		</div>
	</div>
	{% endif %}

	<div id="habbo-info">
		<div id="motto-container" class="clearfix">
			<strong>{{ playerDetails.getName() }}:</strong>
			<div>
				{% if playerDetails.motto is empty %}
				<span title="Click to enter your motto/ status">Click to enter your motto/ status</span>
				{% else %}
				<span title="Click to enter your motto/ status">{{ playerDetails.motto }}</span>
				{% endif %}
				<p style="display: none"><input type="text" maxlength="{{ mottoLength }}" name="motto" value=""/></p>
			</div>
		</div>
		<div id="motto-links" style="display: none"><a href="#" id="motto-cancel">Cancel</a></div>
	</div>

	<ul id="link-bar" class="clearfix">
        <li class="credits">
            <a href="{{ site.sitePath }}/credits">{{ playerDetails.credits }}</a> Credits		</li>
        <li class="club">
            {% if playerDetails.hasClubSubscription() %}
            <a href="{{ site.sitePath }}/club">{{ hcDays }} </a>HC days
            {% else %}
            <a href="{{ site.sitePath }}/club">Join {{ site.siteName }} club &raquo;</a>
            {% endif %}
        </li>
    </ul>

    <div id="habbo-feed">
        <ul id="feed-items">
            {% if unreadMinimail > 0 %}
            <li id="feed-notification">
                You have <a href="#mail">{{ unreadMinimail }} unread {{ unreadMinimail == 1 ? "message" : "messages" }}</a> in your Minimail
            </li>
            {% endif %}
            <li class="small" id="feed-lastlogin">
                Last signed in:
                {{ lastOnline }}            </li>
        </ul>
    </div>

    <p class="last"></p>
</div>

                </div>
                <script type="text/javascript">if (!$(document.body).hasClassName('process-template')) { Rounder.init(); }</script>
</div>
<div id="column2" class="column">
				{% include "habblet/news_promo.tpl" %}

<div class="habblet-container minimail" id="mail">
                        <div class="cbb clearfix blue ">

                            <h2 class="title">My Messages                            </h2>
                        <div id="minimail">
		<div class="minimail-contents">
	    {% include "habblet/minimail/minimail_messages.tpl" %}
		</div>
		<div id="message-compose-wait"></div>
	    <form style="display: none" id="message-compose">
	        <div>To</div>
	        <div id="message-recipients-container" class="input-text" style="width: 426px; margin-bottom: 1em">
	        	<input type="text" value="" id="message-recipients" />
	        	<div class="autocomplete" id="message-recipients-auto">
	        		<div class="default" style="display: none;">Type the name of your friend</div>
	        		<ul class="feed" style="display: none;"></ul>

	        	</div>
	        </div>
	        <div>Subject<br/>
	        <input type="text" style="margin: 5px 0" id="message-subject" class="message-text" maxlength="100" tabindex="2" />
	        </div>
	        <div>Message<br/>
	        <textarea style="margin: 5px 0" rows="5" cols="10" id="message-body" class="message-text" tabindex="3"></textarea>

	        </div>
	        <div class="new-buttons clearfix">
	            <a href="#" class="new-button preview"><b>Preview</b><i></i></a>
	            <a href="#" class="new-button send"><b>Send</b><i></i></a>
	        </div>
	    </form>
	</div>
				<script type="text/javascript">
		L10N.put("minimail.compose", "Compose").put("minimail.cancel", "Cancel")
			.put("bbcode.colors.red", "Red").put("bbcode.colors.orange", "Orange")
	    	.put("bbcode.colors.yellow", "Yellow").put("bbcode.colors.green", "Green")
	    	.put("bbcode.colors.cyan", "Cyan").put("bbcode.colors.blue", "Blue")
	    	.put("bbcode.colors.gray", "Gray").put("bbcode.colors.black", "Black")
	    	.put("minimail.empty_body.confirm", "Are you sure you want to send the message with an empty body?")
	    	.put("bbcode.colors.label", "Color").put("linktool.find.label", " ")
	    	.put("linktool.scope.habbos", "{{ site.siteName }}s").put("linktool.scope.rooms", "Rooms")
	    	.put("linktool.scope.groups", "Groups").put("minimail.report.title", "Report message to moderators");

	    L10N.put("date.pretty.just_now", "just now");
	    L10N.put("date.pretty.one_minute_ago", "1 minute ago");
	    L10N.put("date.pretty.minutes_ago", "{0} minutes ago");
	    L10N.put("date.pretty.one_hour_ago", "1 hour ago");
	    L10N.put("date.pretty.hours_ago", "{0} hours ago");
	    L10N.put("date.pretty.yesterday", "yesterday");
	    L10N.put("date.pretty.days_ago", "{0} days ago");
	    L10N.put("date.pretty.one_week_ago", "1 week ago");
	    L10N.put("date.pretty.weeks_ago", "{0} weeks ago");
		new MiniMail({ pageSize: 10,
		   total: {{ totalMessages }},
		   friendCount: {{ friendCount }},
		   maxRecipients: 50,
		   messageMaxLength: 20,
		   bodyMaxLength: 4096,
		   secondLevel: false});
	</script>
	</div></div>

    <script type="text/javascript">if (!$(document.body).hasClassName('process-template')) { Rounder.init(); }</script>

<div class="habblet-container " id="groups-habblet">
	<div class="cbb clearfix green ">
		<h2 class="title">My Groups</h2>
		<div id="groups-habblet-info" class="habblet-content-info">View the groups you are in or create your own group.</div>
		<div id="groups-habblet-list-container" class="habblet-list-container groups-list">
			<ul class="habblet-list two-cols clearfix">
			{% set i = 0 %}
			{% for group in groups %}
				<li class="{% if (i / 2) % 2 == 0 %}even{% else %}odd{% endif %} {% if i % 2 == 0 %}right{% else %}left{% endif %}" style="background-image: url({{ site.sitePath }}/habbo-imaging/badge/{{ group.getBadge() }}.gif)">
					<a class="item" href="{{ group.generateClickLink() }}">{{ group.getName() }}</a>
				</li>
				{% set i = i + 1 %}
			{% endfor %}
			</ul>
			{% if groups is empty %}<p>You are not a member of any group yet.</p>{% endif %}
			<div class="habblet-button-row clearfix"><a class="new-button" id="purchase-group-button" href="#"><b>Create/buy a Group</b><i></i></a></div>
		</div>
		<div id="groups-habblet-group-purchase-button" class="habblet-list-container"></div>
		<script type="text/javascript">
			L10N.put("purchase.group.title", "Create a Group");
			$("purchase-group-button").observe("click", function(e) { Event.stop(e); GroupPurchase.open(); });
		</script>
	</div>
</div>
<script type="text/javascript">if (!$(document.body).hasClassName('process-template')) { Rounder.init(); }</script>

<div class="habblet-container ">
	<div class="cbb clearfix default ">
		<h2 class="title">Search {{ site.siteName }}s</h2>
		<div class="habblet-content-info">
			<a name="habbo-search">Type in the first characters of the name to search for other {{ site.siteName }}s.</a>
		</div>
		<div id="habbo-search-error-container" style="display: none;"><div id="habbo-search-error" class="rounded rounded-red"></div></div>
		<br clear="all"/>
		<div id="avatar-habblet-list-search">
			<input type="text" id="avatar-habblet-search-string"/>
			<a href="#" id="avatar-habblet-search-button" class="new-button"><b>Search</b><i></i></a>
		</div>
		<br clear="all"/>
		<div id="avatar-habblet-content">
			<div id="avatar-habblet-list-container" class="habblet-list-container">
				<ul class="habblet-list"></ul>
			</div>
			<script type="text/javascript">
				L10N.put("habblet.search.error.search_string_too_long", "The search keyword was too long. Maximum length is 30 characters.");
				L10N.put("habblet.search.error.search_string_too_short", "The search keyword was too short. 2 characters required.");
				L10N.put("habblet.search.add_friend.title", "Add to friend list");
				new HabboSearchHabblet(2, 30);
			</script>
		</div>
	</div>
</div>
<script type="text/javascript">if (!$(document.body).hasClassName('process-template')) { Rounder.init(); }</script>
</div>

<div id="column3" class="column">
{% if staffPickRooms is not empty or staffPickGroups is not empty %}
				<div class="habblet-container ">
						<div class="cbb clearfix red ">
<div class="box-tabs-container clearfix">
    <h2>Staff Picks</h2>
    <ul class="box-tabs">
        <li id="tab-3-1-1"{% if staffPickRooms is not empty %} class="selected"{% endif %}><a href="#">Rooms</a><span class="tab-spacer"></span></li>
        <li id="tab-3-1-2"{% if staffPickRooms is empty %} class="selected"{% endif %}><a href="#">Groups</a><span class="tab-spacer"></span></li>
    </ul>
</div>
    <div id="tab-3-1-1-content"{% if staffPickRooms is empty %} style="display: none"{% endif %}>
<div id="staffpicks-rooms-habblet-list-container" class="habblet-list-container groups-list">
    <ul class="habblet-list">
	{% for room in staffPickRooms %}
        <li class="{{ loop.index is even ? 'even' : 'odd' }} room-occupancy-{{ room.occupancyLevel }}" roomid="{{ room.id }}">
            <div>
                <span class="room-name"><a href="{{ site.sitePath }}/client" target="client" onclick="HabboClient.openOrFocus(this); return false;">{{ room.name }}</a></span>
                {% if room.ownerId > 0 %}<span class="room-owner"><a href="{{ site.sitePath }}/home/{{ room.ownerId }}/id">{{ room.ownerName }}</a></span>{% endif %}
				<p>{{ room.description }}</p>
            </div>
        </li>
	{% else %}
		<li class="even">There are no staff picked rooms.</li>
	{% endfor %}
    </ul>
</div>
    </div>
    <div id="tab-3-1-2-content"{% if staffPickRooms is not empty %} style="display: none"{% endif %}>
<div id="staffpicks-groups-habblet-list-container" class="habblet-list-container groups-list">
    <ul class="habblet-list two-cols clearfix">
	{% set i = 0 %}
	{% for group in staffPickGroups %}
		<li class="{% if (i / 2) % 2 == 0 %}even{% else %}odd{% endif %} {% if i % 2 == 0 %}right{% else %}left{% endif %}" style="background-image: url({{ site.sitePath }}/habbo-imaging/badge/{{ group.getBadge() }}.gif)">
			<a class="item" href="{{ group.generateClickLink() }}">{{ group.getName() }}</a>
		</li>
		{% set i = i + 1 %}
	{% endfor %}
    </ul>
	{% if staffPickGroups is empty %}<p>There are no staff picked groups.</p>{% endif %}
</div>
    </div>
					</div>
				</div>
				<script type="text/javascript">if (!$(document.body).hasClassName('process-template')) { Rounder.init(); }</script>
{% endif %}
{% if recommendedGroups is not empty %}
				<div class="habblet-container ">
                        <div class="cbb clearfix blue ">
						<h2 class="title">Recommended</h2>
						<div id="promogroups-habblet-list-container" class="habblet-list-container groups-list">
							<ul class="habblet-list two-cols clearfix">
							{% set i = 0 %}
							{% for group in recommendedGroups %}
								<li class="{% if (i / 2) % 2 == 0 %}even{% else %}odd{% endif %} {% if i % 2 == 0 %}right{% else %}left{% endif %}" style="background-image: url({{ site.sitePath }}/habbo-imaging/badge/{{ group.getBadge() }}.gif)">
									{% if group.getRoomId() > 0 %}<a href="{{ site.sitePath }}/client" onclick="HabboClient.openOrFocus(this); return false;" target="client" class="group-room"></a>{% endif %}
									<a class="item" href="{{ group.generateClickLink() }}">{{ group.getName() }}</a>
								</li>
								{% set i = i + 1 %}
							{% endfor %}
							</ul>
						</div>
                    </div>
                </div>
                <script type="text/javascript">if (!$(document.body).hasClassName('process-template')) { Rounder.init(); }</script>
{% endif %}
				<div class="habblet-container ">
						<div class="ad-container">
						{% include "base/ads_container.tpl" %}
						</div>
				</div>
				<script type="text/javascript">if (!$(document.body).hasClassName('process-template')) { Rounder.init(); }</script>
</div>

<!--[if lt IE 7]>
<script type="text/javascript">
Pngfix.doPngImageFix();
</script>
<![endif]-->
    </div>
    </div>
{% include "base/footer.tpl" %}

<script type="text/javascript">
HabboView.run();
</script>
</body>
</html>
