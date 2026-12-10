<ul class="guestbook-entries">
	<li id="guestbook-entry--1" class="guestbook-entry">
		<div class="guestbook-author">
			<img src="{{ site.sitePath }}/habbo-imaging/avatarimage?figure={{ playerDetails.getFigure() }}&amp;size=s&amp;direction=4&amp;head_direction=4" alt="" title=""/>
		</div>
		<div class="guestbook-message">
					<div class="online">
				<a href="{{ site.sitePath }}/home/{{ playerDetails.getId() }}/id">{{ playerDetails.getName() }}</a>
			</div>
			<p>{{ message | raw }}</p>
		</div>
		<div class="guestbook-cleaner">&nbsp;</div>
		<div class="guestbook-entry-footer metadata">{{ formattedDate }}</div>
	</li>
</ul>

<div class="guestbook-toolbar clearfix">
<a href="#" class="new-button" id="guestbook-form-continue"><b>Continue Editing</b><i></i></a>
<a href="#" class="new-button" id="guestbook-form-post"><b>Add Entry</b><i></i></a>	
</div>
