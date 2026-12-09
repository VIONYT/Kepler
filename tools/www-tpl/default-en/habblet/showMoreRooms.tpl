<div id="rooms-habblet-list-container-h120" class="recommendedrooms-lite-habblet-list-container">
                <ul class="habblet-list">
{% for room in highestRatedRooms %}
	{% include "habblet/community_room.tpl" %}
{% else %}
	<li class="even">No rooms have been rated yet.</li>
{% endfor %}
        </ul>
            <div id="room-more-data-h120" style="display: none">
                <ul class="habblet-list room-more-data">
{% for room in highestHiddenRatedRooms %}
	{% include "habblet/community_room.tpl" %}
{% endfor %}
                </ul>
            </div>
            <div class="clearfix">
                <a href="#" class="room-toggle-more-data" id="room-toggle-more-data-h120">Show more rooms</a>
            </div>
</div>
<script type="text/javascript">
L10N.put("show.more", "Show more rooms");
L10N.put("show.less", "Show fewer rooms");
var roomListHabblet_h120 = new RoomListHabblet("rooms-habblet-list-container-h120", "room-toggle-more-data-h120", "room-more-data-h120");
</script>
