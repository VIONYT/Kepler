<div id="navi2-container" class="pngbg">
    <div id="navi2" class="pngbg clearfix">
		<ul>
			{% if creditsTab == "coins" %}<li class="selected">Coins</li>{% else %}<li><a href="{{ site.sitePath }}/credits">Coins</a></li>{% endif %}
			{% if creditsTab == "club" %}<li class="selected">{{ site.siteName }} Club</li>{% else %}<li><a href="{{ site.sitePath }}/credits/club">{{ site.siteName }} Club</a></li>{% endif %}
			{% if creditsTab == "collectables" %}<li class="selected last">Collectables</li>{% else %}<li class="last"><a href="{{ site.sitePath }}/credits/collectables">Collectables</a></li>{% endif %}
		</ul>
    </div>
</div>
