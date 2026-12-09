	<li id="guestbook-entry-{{ entry.getId() }}" class="guestbook-entry">
		<div class="guestbook-author">
			<img src="{{ site.sitePath }}/habbo-imaging/avatarimage?figure={{ entry.getAuthorFigure() }}&amp;size=s&amp;direction=4&amp;head_direction=4" alt="{{ entry.getAuthorName() }}" title="{{ entry.getAuthorName() }}"/>
		</div>
			{% if hasDeletePermission or (session.loggedIn and entry.getUserId() == playerDetails.id) %}
			<div class="guestbook-actions">
					<img src="{{ site.staticContentPath }}/web-gallery/images/myhabbo/buttons/delete_entry_button.gif" id="gbentry-delete-{{ entry.getId() }}" class="gbentry-delete" style="cursor:pointer" alt=""/>
					<br/>
			</div>
			{% endif %}
		<div class="guestbook-message">
			<div class="{% if entry.isAuthorOnline() %}online{% else %}offline{% endif %}">
				<a href="{{ site.sitePath }}/home/{{ entry.getUserId() }}/id">{{ entry.getAuthorName() }}</a>
			</div>
			<p>{{ entry.getFormattedMessage() | raw }}</p>
		</div>
		<div class="guestbook-cleaner">&nbsp;</div>
		<div class="guestbook-entry-footer metadata">{{ entry.getCreatedAt() }}</div>
	</li>
