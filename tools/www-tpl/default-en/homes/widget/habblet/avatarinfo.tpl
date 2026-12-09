<div class="avatar-list-info-container">
	<div class="avatar-info-basic clearfix">
		<div class="avatar-list-info-close-container"><a href="#" class="avatar-list-info-close" id="avatar-list-info-close-{{ avatar.getId() }}"></a></div>
		<div class="avatar-info-image">
						<img src="{{ site.sitePath }}/habbo-imaging/avatarimage?figure={{ avatar.getFigure() }}&amp;size=b&amp;direction=4&amp;head_direction=4" alt="{{ avatar.getName() }}" />
		</div>
<h4><a href="{{ site.sitePath }}/home/{{ avatar.getId() }}/id">{{ avatar.getName() }}</a></h4>
<p>
{% if avatarProfile.isOnline() %}
			<img src="{{ site.staticContentPath }}/web-gallery/images/myhabbo/profile/habbo_online_anim.gif" alt="online" />
{% else %}
			<img src="{{ site.staticContentPath }}/web-gallery/images/myhabbo/profile/habbo_offline.gif" alt="offline" />
{% endif %}
</p>
<p>Habbo created on: <b>{{ avatarProfile.getCreatedAt() }}</b></p>
<p><a href="{{ site.sitePath }}/home/{{ avatar.getId() }}/id" class="arrow">View Habbo page</a></p>
	</div>
</div>
