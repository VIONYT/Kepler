{# One thread of the recent topics list on /community (DiscussionTopic "topic", inside a for loop) #}
	<li class="{{ loop.index is even ? 'odd' : 'even' }}">
	<a href="{{ site.sitePath }}/groups/{{ topic.getGroupId() }}/id/discussions/{{ topic.getId() }}/id" class="topic">
		<span>{{ topic.getTopicTitle() }}</span>
	</a>
	<div class="topic-info post-icon">
		<span class="grey">(</span>
			<a href="{{ site.sitePath }}/groups/{{ topic.getGroupId() }}/id/discussions/{{ topic.getId() }}/id/page/1" class="topiclist-page-link secondary">1</a>
			{% if topic.getRecentPages() | length > 0 %}
				...
			{% for page in topic.getRecentPages() %}
			<a href="{{ site.sitePath }}/groups/{{ topic.getGroupId() }}/id/discussions/{{ topic.getId() }}/id/page/{{ page }}" class="topiclist-page-link secondary">{{ page }}</a>
			{% endfor %}
			{% endif %}
		<span class="grey">)</span>
	 </div>
</li>
