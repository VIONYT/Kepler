	<ul class="message-headers">
			<li><b>Subject:</b> {{ minimailMessage.subject }}</li>
			<li><b>From:</b> {{ minimailMessage.senderName }}</li>
			<li><b>To:</b> {{ minimailMessage.toName }}</li>

		</ul>
		<div class="body-text">{{ minimailMessage.getFormattedMessage() | raw }}<br></div>
		<div class="reply-controls">
			<div>
				<div class="new-buttons clearfix">
				{% if minimailMessage.getConversationId() > 0 %}
				<a href="#" class="related-messages" id="rel-{{ minimailMessage.getConversationId() }}" title="Show full conversation"></a>
				{% endif %}
				{% if (minimailLabel == "inbox") or (minimailLabel == "sent") %}
					<a href="#" class="new-button red-button delete"><b>Delete</b><i></i></a>
					<a href="#" class="new-button reply"><b>Reply</b><i></i></a>
				{% endif %}
				{% if minimailLabel == "trash" %}
					<a href="#" class="new-button undelete"><b>Undelete</b><i></i></a>
					<a href="#" class="new-button red-button delete"><b>Delete</b><i></i></a>
				{% endif %}
				</div>
			</div>
			<div style="display: none;">
				<textarea rows="5" cols="10" class="message-text"></textarea><br>
				<div class="new-buttons clearfix">
					<a href="#" class="new-button cancel-reply"><b>Cancel</b><i></i></a>
					<a href="#" class="new-button preview"><b>Preview</b><i></i></a>

					<a href="#" class="new-button send-reply"><b>Send</b><i></i></a>
				</div>
			</div>
		</div>