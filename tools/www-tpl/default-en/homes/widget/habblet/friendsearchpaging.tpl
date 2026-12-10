{% set friendsList = sticker.getFriends(search, currentPage) %}
{% set pages = sticker.getFriendsPages(search) %}

<div id="avatarlist-content">

<div class="avatar-widget-list-container">
<ul id="avatar-list-list" class="avatar-widget-list">

{% if friendsList is not empty %}
	{% for friend in friendsList %}
		<li id="avatar-list-{{ sticker.getId() }}-{{ friend.getUserId() }}" title="{{ friend.getUsername() }}"><div class="avatar-list-open"><a href="#" id="avatar-list-open-link-{{ sticker.getId() }}-{{ friend.getUserId() }}" class="avatar-list-open-link"></a></div>
	<div class="avatar-list-avatar"><img src="{{ site.sitePath }}/habbo-imaging/avatarimage?figure={{ friend.getFigure() }}&amp;size=s&amp;direction=4&amp;head_direction=4" alt="" /></div>
	<h4><a href="{{ site.sitePath }}/home/{{ friend.getUserId() }}/id">{{ friend.getUsername() }}</a></h4>
	<p>

	</p></li>
	{% endfor %}
{% else %}
No friends found.
{% endif %}
</ul>

<div id="avatar-list-info" class="avatar-list-info">

<div class="avatar-list-info-close-container"><a href="#" class="avatar-list-info-close"></a></div>
<div class="avatar-list-info-container"></div>
</div>

</div>

<div id="avatar-list-paging">
	{% if friendsList is not empty %}
    {{ currentPage }} - {{ friendsList|length }} / {{ pages }}    
	<br/>
	
		{% if currentPage > 1 %}
		<a href="#" class="avatar-list-paging-link" id="avatarlist-search-first" >First</a> |
		<a href="#" class="avatar-list-paging-link" id="avatarlist-search-previous" >&lt;&lt;</a> |
		{% else %}
		First | &lt;&lt; |
		{% endif %}
	
		{% if currentPage < pages %}
		<a href="#" class="avatar-list-paging-link" id="avatarlist-search-next" >&gt;&gt;</a> |
		<a href="#" class="avatar-list-paging-link" id="avatarlist-search-last" >Last</a>
		{% else %}
		&gt;&gt; | Last
		{% endif %}
	{% else %}
	0 - 0
	{% endif %}
	<input type="hidden" id="pageNumber" value="{{ currentPage }}" />
    <input type="hidden" id="totalPages" value="{{ pages }}" />
</div>

<script type="text/javascript">
document.observe("dom:loaded", function() {
	window.widget{{ sticker.getId() }} = new FriendsWidget('{{ sticker.getUserId() }}', '{{ sticker.getId() }}');
});
</script>
</div>
		<div class="clear"></div>
