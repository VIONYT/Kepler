				{% if searchResults|length > 0 %}
<ul class="habblet-list">
					{% for details in searchResults %}
						<li class="{% if loop.index % 2 == 0 %}even{% else %}odd{% endif %} offline" homeurl="{{ site.sitePath }}/home/{{ details.id }}/id" style="background-image: url({{ site.sitePath }}/habbo-imaging/avatarimage?figure={{ details.figure | urlencode }}&amp;size=s&amp;direction=2&amp;head_direction=2&amp;crr=0&amp;gesture=sml&amp;frame=1)">
	            	    <div class="item">
	            		    <b>{{ details.name }}</b><br />

	            	    </div>
						
	            	    <div class="lastlogin">
	            	    	<b>Motto</b><br />
	            	    		<span>{{ details.motto }}</span>
	            	    </div>
	            	    <div class="tools">
							{% if not (friendIds contains details.id) %}
	            	    		<a href="#" class="add" avatarid="{{ details.id }}" title="Send friend request"></a>
							{% endif %}
	            	    </div>
	            	    <div class="clear"></div>
	                </li>
					{% endfor %}
</ul>
<div id="habblet-paging-avatar-habblet-list-container">
	<p id="avatar-habblet-list-container-list-paging" class="paging-navigation">
			<span class="disabled">&laquo;</span>
		{% if previousPageId > 0 %}
		<a href="#" class="avatar-habblet-list-container-list-paging-link" id="avatar-habblet-list-container-list-page-{{ previousPageId }}">{{ previousPageId }}</a>
		{% endif %}
		<span class="current">{{ currentPage }}</span>
		{% if nextPageId > 0 %}
		<a href="#" class="avatar-habblet-list-container-list-paging-link" id="avatar-habblet-list-container-list-page-{{ nextPageId }}">{{ nextPageId }}</a>
		{% endif %}
		<span class="disabled">&raquo;</span>			        
	</p>
<input type="hidden" id="avatar-habblet-list-container-pageNumber" value="{{ currentPage }}"/>
<input type="hidden" id="avatar-habblet-list-container-totalPages" value="{{ totalPages }}"/>
</div>
				{% else %}
					<div class="box-content">{{ site.siteName }} not found. Please make sure you have typed his or her name correctly and try again. </div>
				{% endif %}