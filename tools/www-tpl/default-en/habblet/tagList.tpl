{# Tag cloud of user tags (pairs tag -> font size). There is no tag search page, so the tags are not links. #}
<div class="habblet box-content">
{% if tagCloud | length > 0 %}
    <ul class="tag-list">
	{% for kvp in tagCloud %}
		<li><span class="tag" style="font-size: {{ kvp.getValue() }}px;">{{ kvp.getKey() }}</span></li>
	{% endfor %}
	</ul>
{% else %}
No tags to display.
{% endif %}
</div>
