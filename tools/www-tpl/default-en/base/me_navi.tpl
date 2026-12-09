	<div id="navi2-container" class="pngbg">
		<div id="navi2" class="pngbg clearfix">
			<ul>
				{% if meTab == "home" %}<li class="selected">Home</li>{% else %}<li><a href="{{ site.sitePath }}/me">Home</a></li>{% endif %}
				<li><a href="{{ site.sitePath }}/home/{{ playerDetails.id }}/id">My Page</a></li>
				{% if meTab == "settings" %}<li class="selected">Account Settings</li>{% else %}<li><a href="{{ site.sitePath }}/profile">Account Settings</a></li>{% endif %}
				{% if meTab == "club" %}<li class="selected last">{{ site.siteName }} Club</li>{% else %}<li class="last"><a href="{{ site.sitePath }}/club">{{ site.siteName }} Club</a></li>{% endif %}
			</ul>
		</div>
	</div>
