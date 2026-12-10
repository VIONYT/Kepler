<div id="profile-tags-container">
{% if (tags|length) == 0 %}
No tags.
{% else %}
	{% for tag in tags %}
    <span class="tag-search-rowholder">
        <span class="tag">{{ tag }}</span>
		<img id="tag-img-added" border="0" class="tag-none-link" src="{{ site.staticContentPath }}/web-gallery/images/buttons/tags/tag_button_dim.gif" />
	</span>
	{% endfor %}
{% endif %}
</div>
