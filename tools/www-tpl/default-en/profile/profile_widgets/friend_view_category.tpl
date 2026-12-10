<div id="friend-list-header-container" class="clearfix">
    <div id="friend-list-header">
        <div class="page-limit">
            <div class="big-icons friend-header-icon">Friends                <br />Show
           		{% if pageLimit != 30 %}<a class="category-limit" id="pagelimit-30">30</a>{% else %}30{% endif %} |
                {% if pageLimit != 50 %}<a class="category-limit" id="pagelimit-50">50</a>{% else %}50{% endif %} |
                {% if pageLimit != 100 %}<a class="category-limit" id="pagelimit-100">100</a>{% else %}100{% endif %}
            </div>
        </div>
    </div>
<div id="friend-list-paging">
	{% if currentPage > 2 %}<a href="#" class="friend-list-page" id="page-1">&lt;&lt;</a>{% endif %}
	{% if currentPage > 1 %}<a href="#" class="friend-list-page" id="page-{{ currentPage - 1 }}">{{ currentPage - 1 }}</a> |{% endif %}
	{{ currentPage }} |
	{% if currentPage < pages %}<a href="#" class="friend-list-page" id="page-{{ currentPage + 1 }}">{{ currentPage + 1 }}</a> |{% endif %}
	{% if currentPage + 1 < pages %}<a href="#" class="friend-list-page" id="page-{{ pages }}">&gt;&gt;</a>{% endif %}
</div>
</div>

<form id="friend-list-form" method="post" action="{{ site.sitePath }}/friendmanagement/ajax/deletefriends">
    <table id="friend-list-table" border="0" cellpadding="0" cellspacing="0">
        <thead>
            <tr class="friend-list-header">
                <th class="friend-select" />
                <th class="friend-name"><a class="sort">Name</a></th>
                <th class="friend-login"><a class="sort">Last login</a></th>
                <th class="friend-remove">Remove</th>
            </tr>
        </thead>
        <tbody>
		{% for friend in friends %}
			<tr class="{% if loop.index % 2 == 0 %}odd{% else %}even{% endif %}">
               <td><input type="checkbox" name="friendList[]" value="{{ friend.id }}" /></td>
               <td class="friend-name">{{ friend.username }}</td>
               <td class="friend-login" title="{{ friend.lastLogin }}">{{ friend.lastLogin }}</td>
               <td class="friend-remove"><div id="remove-friend-button-{{ friend.id }}" class="friendmanagement-small-icons friendmanagement-remove remove-friend"></div></td>
            </tr>
		{% else %}
			<tr class="even"><td colspan="4">No friends were found.</td></tr>
		{% endfor %}
        </tbody>
    </table>
    <a class="select-all" id="friends-select-all" href="#">Select all</a> |
    <a class="deselect-all" href="#" id="friends-deselect-all">Deselect all</a>

<div id="category-options" class="clearfix">
	<div class="friend-del"><a class="new-button red-button cancel-icon" href="#" id="delete-friends"><b><span></span>Delete selected friends</b><i></i></a></div>
	<noscript><input type="submit" value="Delete selected friends" class="submit" /></noscript>
</div>
</form>
