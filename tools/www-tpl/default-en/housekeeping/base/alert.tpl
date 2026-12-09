{% if alert.hasAlert %}
<div class="alert alert-{{ alertColour | default('info') }}">{{ alert.message }}</div>
{% endif %}
