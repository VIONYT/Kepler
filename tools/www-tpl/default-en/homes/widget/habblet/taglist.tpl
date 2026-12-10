{% set tags = sticker.getTags() %}
<div id="profile-tags-container">
{% if tags is empty %}
No tags.
{% else %}
	{% for tag in tags %}
    <span class="tag-search-rowholder"><span class="tag">{{ tag }}</span></span>
	{% endfor %}
{% endif %}
</div>
