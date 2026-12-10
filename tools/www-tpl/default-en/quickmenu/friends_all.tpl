{% if (onlineFriends|length == 0) and (offlineFriends|length == 0) %}

<ul id="quickmenu-friends">
<li class="odd">No friends were found.</li>
</ul>

{% else %}

<ul id="online-friends">
{% for friend in onlineFriends %}
	{% if loop.index % 2 == 0 %}
	<li class="even">
	{% else %}
	<li class="odd">
	{% endif %}
	<a href="{{ site.sitePath }}/home/{{ friend.id }}/id">{{ friend.username }}</a>
</li>
{% endfor %}

</ul>

<ul id="offline-friends">

{% for friend in offlineFriends %}
	{% if loop.index % 2 == 0 %}
	<li class="even">
	{% else %}
	<li class="odd">
	{% endif %}
	<a href="{{ site.sitePath }}/home/{{ friend.id }}/id">{{ friend.username }}</a>
</li>
{% endfor %}

</ul>


{% endif %}