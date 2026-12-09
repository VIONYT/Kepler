
<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Transitional//EN"
        "http://www.w3.org/TR/xhtml1/DTD/xhtml1-transitional.dtd">
<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="en" lang="en">
<head>
	<meta http-equiv="content-type" content="text/html" />
	<title>{{ site.siteName }}: Account Settings </title>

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

<script src="{{ site.staticContentPath }}/web-gallery/static/js/settings.js" type="text/javascript"></script>
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/settings.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/friendmanagement.css" type="text/css" />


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

{% include "base/header.tpl" %}

<div id="content-container">
{% set meTab = "settings" %}
{% include "base/me_navi.tpl" %}

<div id="container">
	<div id="content" style="position: relative" class="clearfix">
    <div>
<div class="content">
<div class="habblet-container" style="float:left; width:210px;">
<div class="cbb settings">

<h2 class="title">Account Settings</h2>
<div class="box-content">
            <div id="settingsNavigation">
            <ul>
				{% if tab == 2 %}<li class="selected">My Preferences</li>{% else %}<li><a href="{{ site.sitePath }}/profile?tab=2">My Preferences</a></li>{% endif %}
				{% if tab == 3 %}<li class="selected">My Email</li>{% else %}<li><a href="{{ site.sitePath }}/profile?tab=3">My Email</a></li>{% endif %}
				{% if tab == 4 %}<li class="selected">My Password</li>{% else %}<li><a href="{{ site.sitePath }}/profile?tab=4">My Password</a></li>{% endif %}
				{% if tab == 5 %}<li class="selected">Friend Management</li>{% else %}<li><a href="{{ site.sitePath }}/profile?tab=5">Friend Management</a></li>{% endif %}
				{% if tab == 6 %}<li class="selected">Trade Settings</li>{% else %}<li><a href="{{ site.sitePath }}/profile?tab=6">Trade Settings</a></li>{% endif %}
            </ul>
            </div>
</div></div>
    {% include "profile/profile_widgets/join_club.tpl" %}
</div>
{% if tab == 5 %}
<div id="friend-management" class="habblet-container">
                <div class="cbb clearfix settings">
                    <h2 class="title">Friend Management</h2>
                    <div id="friend-management-container" class="box-content">
                        <div id="category-view" class="clearfix">
                            <div id="search-view">
                                Search for a friend below:
				                <div id="friend-search" class="friendlist-search">
					                <input type="text" maxlength="32" id="friend_query" class="friend-search-query" />
					                <a class="friendlist-search new-button search-icon" id="friend-search-button"><b><span></span></b><i></i></a>
					            </div>
                            </div>
						</div>
                        <div id="friend-list" class="clearfix">
{% include "profile/profile_widgets/friend_view_category.tpl" %}
                        </div>
                    </div>
                </div>
</div>
<script type="text/javascript">
        L10N.put("friendmanagement.tooltip.deletefriends", "<p>Are you sure you want to delete these selected friends?</p><div class=\"friendmanagement-small-icons friendmanagement-save friendmanagement-tip-delete\"\>\n    <a class=\"friends-delete-button\" id=\"delete-friends-button\"\>Delete</a\>\n</div\>\n<div class=\"friendmanagement-small-icons friendmanagement-remove friendmanagement-tip-cancel\"\>\n    <a id=\"cancel-delete-friends\"\>Cancel</a\>\n</div\>\n\n");
        L10N.put("friendmanagement.tooltip.deletefriend", "<p>Are you sure you want to delete this friend?</p><div class=\"friendmanagement-small-icons friendmanagement-save friendmanagement-tip-delete\"\>\n    <a id=\"delete-friend-%friend_id%\"\>Delete</a\>\n</div\>\n<div class=\"friendmanagement-small-icons friendmanagement-remove friendmanagement-tip-cancel\"\>\n    <a id=\"remove-friend-can-%friend_id%\"\>Cancel</a\>\n</div\>");
        new FriendManagement({ currentCategoryId: 0, pageListLimit: {{ pageLimit }}, pageNumber: 1});
</script>
{% else %}
    <div class="habblet-container " style="float:left; width: 560px;">
        <div class="cbb clearfix settings">
{% if tab == 3 %}
            <h2 class="title">Change Your Email Settings</h2>
{% elseif tab == 4 %}
            <h2 class="title">Change Your Password</h2>
{% elseif tab == 6 %}
            <h2 class="title">Trade Settings</h2>
{% else %}
            <h2 class="title">Change your profile</h2>
{% endif %}
            <div class="box-content">

{% if formMessage is not empty %}
<div class="rounded rounded-{{ formColour }}">{{ formMessage }}<br />	</div><br />
{% endif %}

{% if tab == 3 %}
<form action="{{ site.sitePath }}/profile/emailupdate" method="post" id="emailform">
<h3>Give your current details</h3>
<p>
 <label for="currentpassword">Current password</label><br />
 <input type="password" size="32" maxlength="32" name="password" id="currentpassword" class="currentpassword " />
</p>
<h3>Enter your new email address</h3>
<p>
<label for="email">Email address:</label><br />
<input type="text" name="email" id="email" size="32" maxlength="48" value="{{ email }}" />
</p>
<div class="settings-buttons">
<input type="submit" value="Save changes" name="save" class="submit" />
</div>
</form>
{% elseif tab == 4 %}
<p>If someone told you to come here and change your password in return for a reward, do not change your password!</p>
<form action="{{ site.sitePath }}/profile/passwordupdate" method="post" id="pwform">
<h3>Give your current details</h3>
<p>
 <label for="currentpassword">Current password</label><br />
 <input type="password" size="32" name="currentpassword" id="currentpassword" class="currentpassword " />
</p>
<h3>Enter new password</h3>
<p>Your new password must have 6 to 32 characters, with at least one letter and one number or special character.</p>
<p>
 <label for="bean_password">New password</label><br />
 <input type="password" size="32" maxlength="32" name="newpassword" value="" id="bean_password" />
</p>
<p>
 <label for="bean_retypedPassword">New password (again)</label><br />
 <input type="password" size="32" maxlength="32" name="newpasswordconfirm" value="" id="bean_retypedPassword" />
</p>
<div class="settings-buttons">
<input type="submit" value="Change password" name="save" class="submit" />
</div>
</form>
{% elseif tab == 6 %}
<form action="{{ site.sitePath }}/profile/securitysettingupdate" method="post" id="securitySettingForm">
{% if tradeBanned %}
<p>You are banned from trading until {{ tradeBanExpiry }}.</p>
{% elseif tradeEnabled %}
<p>Trading is active. To deactivate it, choose 'Deactivate', confirm your password and save the changes.</p>
{% else %}
<p>Trading is inactive. To activate it, choose 'Allow', confirm your password and save the changes.</p>
{% endif %}
<p>
<label><input type="radio" name="tradingsetting" value="true" {% if tradeEnabled %}checked="checked"{% endif %} /> Allow</label>
<label><input type="radio" name="tradingsetting" value="false" {% if not tradeEnabled %}checked="checked"{% endif %} /> Deactivate</label>
</p>
<p>
<label for="currentpassword">Current password:</label><br />
<input type="password" size="32" maxlength="32" name="password" id="currentpassword" class="currentpassword" />
</p>
<div class="settings-buttons">
<input type="submit" value="Save changes" name="save" class="submit" />
</div>
</form>
{% else %}
<form action="{{ site.sitePath }}/profile/profileupdate" method="post" id="profileForm">
<h3>Your motto</h3>
<p>
Your motto is what other {{ site.siteName }}s will see on your {{ site.siteName }} Home page and beneath your {{ site.siteName }} in the Hotel.</p>
<p>
<span class="label">Motto:</span>
<input type="text" name="motto" size="32" maxlength="{{ mottoLength }}" value="{{ playerDetails.motto }}" id="avatarmotto" />
</p>

<h3>Your page</h3>
<p>
Who can view your homepage:<br />
<label><input type="radio" name="visibility" value="EVERYONE" {% if profileVisible %}checked="checked"{% endif %} />Visible to everyone</label>
<label><input type="radio" name="visibility" value="NOBODY" {% if not profileVisible %}checked="checked"{% endif %} />Invisible to everyone</label>
</p>

<h3>Word Filter</h3>
<p>
<label><input type="checkbox" name="wordFilterSetting" value="false" {% if not playerDetails.isWordFilterEnabled() %}checked="checked"{% endif %} /> Turn bad language filter off.</label>
</p>

<h3>Friend Requests</h3>
<p>
<label><input type="checkbox" name="allowFriendRequests" value="true" {% if playerDetails.isAllowFriendRequests() %}checked="checked"{% endif %} /> Friend requests enabled</label>
</p>

<h3>Friend Follow</h3>
<p>
Ability for other people to follow users between rooms:<br />
<label><input type="radio" name="followFriendSetting" value="true" {% if playerDetails.doesAllowStalking() %}checked="checked"{% endif %} />Friends</label>
<label><input type="radio" name="followFriendSetting" value="false" {% if not playerDetails.doesAllowStalking() %}checked="checked"{% endif %} />Nobody</label>
</p>

<h3>Online Status</h3>
<p>
Select who can see your online status:<br />
<label><input type="radio" name="showOnlineStatus" value="true" {% if playerDetails.isOnlineStatusVisible() %}checked="checked"{% endif %} />Everybody</label>
<label><input type="radio" name="showOnlineStatus" value="false" {% if not playerDetails.isOnlineStatusVisible() %}checked="checked"{% endif %} />Nobody</label>
</p>
<p>Changes to the word filter, friend requests, friend follow and online status apply in the hotel from your next login.</p>

<div class="settings-buttons">
<input type="submit" value="Save changes" name="save" class="submit" />
</div>
</form>
{% endif %}

</div>
</div>
</div>
{% endif %}
</div>
</div>

<div id="column3" class="column">
				<div class="habblet-container ">
						<div class="ad-container">
						</div>
				</div>
</div>

    </div>

{% include "base/footer.tpl" %}

<script type="text/javascript">
HabboView.run();
</script>

</body>
</html>
