{# Tag cloud of user tags (pairs tag -> font size), links go to the tag search. #}
<div class="habblet box-content">
{% if tagCloud | length > 0 %}
    <ul class="tag-list">
	{% for kvp in tagCloud %}
		<li><a href="{{ site.sitePath }}/tag/{{ kvp.getKey() | urlencode }}" class="tag" style="font-size: {{ kvp.getValue() }}px;">{{ kvp.getKey() }}</a></li>
	{% endfor %}
	</ul>
{% else %}
No tags to display.
{% endif %}
</div>
