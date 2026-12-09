{# One room of the community room lists (CommunityRoom "room", inside a for loop). The v14 client has no room
   forwarding from the website, so the link only opens or focuses the hotel window. #}
<li class="{{ loop.index is even ? 'even' : 'odd' }}">
    <span class="clearfix enter-room-link room-occupancy-{{ room.occupancyLevel }}" title="Go to room" roomid="{{ room.id }}">
	    <span class="room-enter"><a href="{{ site.sitePath }}/client" target="client" onclick="HabboClient.openOrFocus(this); return false;">Enter {{ site.siteName }} Hotel</a></span>
	    <span class="room-name">{{ room.name }}</span>
	    <span class="room-description">{{ room.description }}</span>
		{% if room.ownerId > 0 %}<span class="room-owner">Owner: <a href="{{ site.sitePath }}/home/{{ room.ownerId }}/id">{{ room.ownerName }}</a></span>{% endif %}
    </span>
</li>
