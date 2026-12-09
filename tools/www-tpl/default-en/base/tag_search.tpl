			<form name="tag_search_form" action="{{ site.sitePath }}/tag/search" class="search-box">
				<input type="text" name="tag" id="search_query" value="{{ tag }}" maxlength="20" class="search-box-query" style="float: left"/>
				<a onclick="$(this).up('form').submit(); return false;" href="#" class="new-button search-icon" style="float: left"><b><span></span></b><i></i></a>
				<noscript><input type="submit" value="Search" /></noscript>
			</form>
			<div class="clearfix"></div>
			{% if tag is not empty %}
			{% if (tagUsers | length) + (tagGroups | length) == 0 %}
				<p class="search-result-count">No results found.</p>
			{% else %}
				<p class="search-result-count">{{ (tagUsers | length) + (tagGroups | length) }} result(s) for "{{ tag }}"</p>
			{% endif %}
			<p class="search-result-divider"></p>

			<table border="0" cellpadding="0" cellspacing="0" width="100%" class="search-result">
				<tbody>
				{% for user in tagUsers %}
				<tr class="{% if loop.index % 2 == 0 %}odd{% else %}even{% endif %}">
					<td class="image" style="width:39px;">
						<img src="{{ site.sitePath }}/habbo-imaging/avatarimage?figure={{ user.figure | urlencode }}&amp;size=s" alt="" align="left"/>
					</td>
					<td class="text">
						<a href="{{ site.sitePath }}/home/{{ user.id }}/id" class="result-title">{{ user.name }}</a><br/>
						<span class="result-description">{{ user.motto }}</span>
					</td>
				</tr>
				{% endfor %}
				{% for group in tagGroups %}
				<tr class="{% if loop.index % 2 == 0 %}odd{% else %}even{% endif %}">
					<td class="image" style="width:39px;">
						<img src="{{ site.sitePath }}/habbo-imaging/badge/{{ group.getBadge() | urlencode }}.gif" alt="" align="left"/>
					</td>
					<td class="text">
						<a href="{{ group.generateClickLink() }}" class="result-title">{{ group.getName() }}</a><br/>
						<span class="result-description">{{ group.getDescription() }}</span>
					</td>
				</tr>
				{% endfor %}
				</tbody>
			</table>
			{% endif %}
