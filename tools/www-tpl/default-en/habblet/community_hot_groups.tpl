<div id="hotgroups-habblet-list-container" class="habblet-list-container groups-list">
    <ul class="habblet-list two-cols clearfix">
		{% for group in hotGroups %}
		<li class="{% if (loop.index / 2) % 2 == 0 %}even{% else %}odd{% endif %} {% if loop.index % 2 == 0 %}right{% else %}left{% endif %}" style="background-image: url({{ site.sitePath }}/habbo-imaging/badge/{{ group.getBadge() }}.gif)">
			<a class="item" href="{{ group.generateClickLink() }}"><span class="index">{{ loop.index + 1 }}.</span> {{ group.getName() }}</a>
		</li>
		{% else %}
		<li class="even left">There are no groups yet.</li>
		{% endfor %}
	</ul>
    <div id="hotgroups-list-hidden-h122" style="display: none">
    <ul class="habblet-list two-cols clearfix">
		{% for group in hotHiddenGroups %}
		<li class="{% if (loop.index / 2) % 2 == 0 %}even{% else %}odd{% endif %} {% if loop.index % 2 == 0 %}right{% else %}left{% endif %}" style="background-image: url({{ site.sitePath }}/habbo-imaging/badge/{{ group.getBadge() }}.gif)">
			<a class="item" href="{{ group.generateClickLink() }}"><span class="index">{{ hotGroups | length + loop.index + 1 }}.</span> {{ group.getName() }}</a>
		</li>
		{% endfor %}
	</ul>
</div>
    <div class="clearfix">
        <a href="#" class="hotgroups-toggle-more-data secondary" id="hotgroups-toggle-more-data-h122">Show more Groups</a>
    </div>
<script type="text/javascript">
L10N.put("show.more.groups", "Show more Groups");
L10N.put("show.less.groups", "Show less Groups");
var hotGroupsMoreDataHelper = new MoreDataHelper("hotgroups-toggle-more-data-h122", "hotgroups-list-hidden-h122","groups");
</script>
</div>
