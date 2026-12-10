{% include "housekeeping/base/header.tpl" %}
<form class="col-md-6" method="get" action="{{ hkPath }}/users/search">
  <div class="form-group">
    <label>Search by</label>
    <select name="field" class="form-control">
      <option value="username"{% if field == 'username' %} selected{% endif %}>Name contains</option>
      <option value="id"{% if field == 'id' %} selected{% endif %}>User ID</option>
      <option value="email"{% if field == 'email' %} selected{% endif %}>Email</option>
    </select>
  </div>
  <div class="form-group">
    <input type="text" name="query" class="form-control" value="{{ query }}" placeholder="Looking for..." required>
  </div>
  <button type="submit" class="btn btn-primary">Search</button>
</form>
{% if players is not null %}
<h2>Search results</h2>
<div class="table-responsive">
  <table class="table table-striped">
    <thead><tr><th>ID</th><th>Name</th><th>Email</th><th>Motto</th><th>Credits</th><th>Rank</th><th>Last online</th></tr></thead>
    <tbody>
      {% for player in players %}
      <tr>
        <td>{{ player.id }}</td>
        <td><a href="{{ hkPath }}/users/edit?id={{ player.id }}">{{ player.username }}</a></td>
        <td>{{ player.email }}</td>
        <td>{{ player.motto }}</td>
        <td>{{ player.credits }}</td>
        <td>{{ player.rank }}</td>
        <td>{{ player.lastOnline | default('never') }}</td>
      </tr>
      {% else %}
      <tr><td colspan="7">No users found.</td></tr>
      {% endfor %}
    </tbody>
  </table>
</div>
{% endif %}
{% include "housekeeping/base/footer.tpl" %}
