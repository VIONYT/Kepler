<ul id="quickmenu-rooms">
{% for room in rooms %}
	<li class="{% if loop.index % 2 == 0 %}odd{% else %}even{% endif %}"><a href="{{ site.sitePath }}/client" onclick="HabboClient.openOrFocus(this); return false;" target="client" id="room-navigation-link_{{ room.id }}">{{ room.name }}</a></li>
{% else %}
	<li class="odd">You don't have any rooms yet</li>
{% endfor %}
</ul>
<p class="create-room"><a href="{{ site.sitePath }}/client" onclick="HabboClient.openOrFocus(this); return false;" target="client">Create a new room in the hotel</a></p>
