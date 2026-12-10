{% if articles|length > 0 %}
<h2>{{ header }}</h2>
<ul>
{% for article in articles %}
<li>
	{% if article.id == currentArticle.id %}
	<a href="{{ site.sitePath }}/{{ articleLink }}/{{ article.getUrl() }}{{ urlSuffix }}" class="article-5">{% if not article.isPublished() %}DRAFT: {% endif %}{{ article.title }}&nbsp;&raquo;</a>
	{% else %}
	<a href="{{ site.sitePath }}/{{ articleLink }}/{{ article.getUrl() }}{{ urlSuffix }}" class="article-{{ loop.index < 5 ? loop.index : loop.index + 1 }}">{% if not article.isPublished() %}DRAFT: {% endif %}{{ article.title }}&nbsp;&raquo;</a>
	{% endif %}
</li>
{% endfor %}
</ul>
{% endif %}
