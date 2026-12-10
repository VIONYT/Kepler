{% if tagCloud|length > 0 %}
<ul class="tag-list">
{% for kvp in tagCloud %}
<li><a href="{{ site.sitePath }}/tag/{{ kvp.getKey() | urlencode }}" class="tag" style="font-size:{{ kvp.getValue() }}px">{{ kvp.getKey() }}</a> </li>
{% endfor %}
</ul>
{% else %}
No tags to display.
{% endif %}
