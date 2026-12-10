{# News box of /me and /community: needs "articles" (up to 5, newest first) #}
				<div class="habblet-container news-promo">
						<div class="cbb clearfix notitle ">

						<div id="newspromo">
	{% if articles is empty %}
        <div id="topstories">
	        <div class="topstory">
	            <h4>Latest news</h4>
	            <p class="summary">There is no news.</p>
	        </div>
        </div>
	{% else %}
        <div id="topstories">
		{% for article in articles | slice(0, min(3, articles | length)) %}
	        <div class="topstory" style="background-image: url({{ article.getLiveTopStory() }}){% if not loop.first %}; display: none{% endif %}">
	            <h4>Latest news</h4>
	            <h3><a href="{{ site.sitePath }}/articles/{{ article.getUrl() }}">{% if not article.isPublished() %}*{% endif %}{{ article.title }}</a></h3>
	            <p class="summary">
	            {{ article.shortStory }}	            </p>
	            <p>
	                <a href="{{ site.sitePath }}/articles/{{ article.getUrl() }}">Read more &raquo;</a>
	            </p>
	        </div>
		{% endfor %}
            <div id="topstories-nav" style="display: none"><a href="#" class="prev">&laquo; Previous</a><span>1</span> / {{ articles | slice(0, min(3, articles | length)) | length }}<a href="#" class="next">Next &raquo;</a></div>
        </div>
	{% endif %}
        <ul class="widelist">
		{% if articles | length > 3 %}
		{% for article in articles | slice(3, articles | length) %}
            <li class="{{ loop.index is even ? 'even' : 'odd' }}">
                <a href="{{ site.sitePath }}/articles/{{ article.getUrl() }}">{% if not article.isPublished() %}*{% endif %}{{ article.title }}</a><div class="newsitem-date">{{ article.getDate() }}</div>
            </li>
		{% endfor %}
		{% endif %}
            <li class="last"><a href="{{ site.sitePath }}/articles">More news &raquo;</a></li>
        </ul>
</div>
<script type="text/javascript">
	document.observe("dom:loaded", function() { NewsPromo.init(); });
</script>
					</div>
				</div>
				<script type="text/javascript">if (!$(document.body).hasClassName('process-template')) { Rounder.init(); }</script>
