{% include "housekeeping/base/header.tpl" %}
<h2>Ban a user</h2>
<form class="col-md-6" method="post" action="{{ hkPath }}/bans/ban">
  <input type="hidden" name="csrf" value="{{ csrfToken }}">
  <div class="form-group">
    <label>Username</label>
    <input type="text" name="username" class="form-control" value="{{ username }}" required>
  </div>
  <div class="form-group">
    <label>Length in hours (max. 100000)</label>
    <input type="number" name="hours" class="form-control" min="1" max="100000" value="24" required>
  </div>
  <div class="form-group">
    <label>Reason (shown to the user)</label>
    <input type="text" name="reason" class="form-control" maxlength="255" required>
  </div>
  <div class="form-group">
    <label><input type="checkbox" name="ip" value="true"> Also ban the last IP address of the user</label>
  </div>
  <button type="submit" class="btn btn-danger">Ban</button>
</form>
<h2 class="mt-4">Active bans</h2>
<div style="margin:10px">
  {% if hasNext %}<a class="btn btn-info" href="{{ hkPath }}/bans?page={{ page + 1 }}">Next page</a>{% endif %}
  {% if page > 0 %}<a class="btn btn-warning" href="{{ hkPath }}/bans?page={{ page - 1 }}">Go back</a>{% endif %}
</div>
<div class="table-responsive">
  <table class="table table-striped">
    <thead><tr><th>Type</th><th>Value</th><th>Reason</th><th>Banned until</th><th></th></tr></thead>
    <tbody>
      {% for ban in bans %}
      <tr>
        <td>{{ ban.type }}</td>
        <td>{{ ban.value }}{% if ban.username is not null %} - {{ ban.username }}{% endif %}</td>
        <td>{{ ban.message }}</td>
        <td>{{ ban.bannedUntil }}</td>
        <td>
          <form method="post" action="{{ hkPath }}/bans/unban" onsubmit="return confirm('Remove this ban?');">
            <input type="hidden" name="csrf" value="{{ csrfToken }}">
            <input type="hidden" name="type" value="{{ ban.type }}">
            <input type="hidden" name="value" value="{{ ban.value }}">
            <button type="submit" class="btn btn-warning btn-sm">Unban</button>
          </form>
        </td>
      </tr>
      {% else %}
      <tr><td colspan="5">There are no active bans.</td></tr>
      {% endfor %}
    </tbody>
  </table>
</div>
{% include "housekeeping/base/footer.tpl" %}
