{% include "housekeeping/base/header.tpl" %}
<p>All settings of the hotel (table settings). The website and the game server use changes at once (settings the game server only reads at startup still need a restart).</p>
<form method="post" action="{{ hkPath }}/configurations">
  <input type="hidden" name="csrf" value="{{ csrfToken }}">
  <div class="table-responsive">
    <table class="table table-striped">
      <thead><tr><th>Name</th><th>Value</th></tr></thead>
      <tbody>
        {% for config in configs %}
        <tr>
          <td>{{ config.key }}</td>
          <td><input type="text" name="{{ config.key }}" class="form-control" value="{{ config.value }}"><input type="hidden" name="orig:{{ config.key }}" value="{{ config.value }}"></td>
        </tr>
        {% endfor %}
      </tbody>
    </table>
  </div>
  <button type="submit" class="btn btn-info">Save Configuration</button>
</form>
{% include "housekeeping/base/footer.tpl" %}
