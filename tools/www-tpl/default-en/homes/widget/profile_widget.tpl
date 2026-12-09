{% set group = sticker.getFavouriteGroup(user) %}
<div class="movable widget ProfileWidget" id="widget-{{ sticker.getId() }}" style="left: {{ sticker.getX() }}px; top: {{ sticker.getY() }}px; z-index: {{ sticker.getZ() }}">
<div class="w_skin_{{ sticker.getSkin() }}">
	<div class="widget-corner" id="widget-{{ sticker.getId() }}-handle">
		<div class="widget-headline"><h3>
{% if editMode %}
<img src="{{ site.staticContentPath }}/web-gallery/images/myhabbo/icon_edit.gif" width="19" height="18" class="edit-button" id="widget-{{ sticker.getId() }}-edit" />
<script language="JavaScript" type="text/javascript">
Event.observe("widget-{{ sticker.getId() }}-edit", "click", function(e) { openEditMenu(e, {{ sticker.getId() }}, "widget", "widget-{{ sticker.getId() }}-edit"); }, false);
</script>
{% endif %}
		<span class="header-left">&nbsp;</span><span class="header-middle">MY PROFILE</span><span class="header-right">&nbsp;</span></h3>
		</div>	
	</div>
	<div class="widget-body">
		<div class="widget-content">
	<div class="profile-info">		
		<div class="name" style="float: left">
		<span class="name-text">{{ user.getName() }}</span>
		</div>

		<br class="clear" />
		
		{% if profile.isOnline() %}
					<img alt="online" src="{{ site.staticContentPath }}/web-gallery/images/myhabbo/profile/habbo_online_anim.gif" />
		{% else %}
					<img alt="offline" src="{{ site.staticContentPath }}/web-gallery/images/myhabbo/profile/habbo_offline.gif" />
		{% endif %}
		<div class="birthday text">
			Created on:
		</div>
		<div class="birthday date">
			{{ profile.getCreatedAt() }}		</div>

    	<div>
		{% if group is not null %}
		<img src="{{ site.sitePath }}/habbo-imaging/badge/{{ group.getBadge() }}.gif" title="{{ group.getName() }}" alt="{{ group.getName() }}" />
		{% endif %}
		
		{% if user.getShowBadge() and user.getCurrentBadge() is not empty %}
		<img src="{{ site.staticContentPath }}/c_images/album1584/{{ user.getCurrentBadge() }}.gif" title="{{ user.getCurrentBadge() }}" alt="{{ user.getCurrentBadge() }}" />
		{% endif %}
		</div>
	</div>
	<div class="profile-figure">
			<img alt="{{ user.getName() }}" src="{{ site.sitePath }}/habbo-imaging/avatarimage?figure={{ user.getFigure() }}&amp;size=b&amp;direction=4&amp;head_direction=4" />
	</div>
		<div class="profile-motto">
		{{ user.getMotto() }}
				<div class="clear"></div>
	</div>
    <div id="profile-tags-panel">
    <div id="profile-tag-list">
{% include "homes/widget/habblet/taglist.tpl" %}
    </div>
    </div>
		<div class="clear"></div>
		</div>
	</div>
</div>
</div>
