{% include "housekeeping/base/header.tpl" %}
<p>Welcome to the housekeeping of {{ site.siteName }}. Here you can manage users, bans, news and hotel settings.</p>
<div class="table-responsive col-md-4">
  <table class="table table-striped">
    <tbody>
      <tr><td>Users</td><td>{{ stats.users }}</td></tr>
      <tr><td>Users online</td><td>{{ site.usersOnline }}</td></tr>
      <tr><td>Room items</td><td>{{ stats.roomItems }}</td></tr>
      <tr><td>Inventory items</td><td>{{ stats.inventoryItems }}</td></tr>
      <tr><td>Groups</td><td>{{ stats.groups }}</td></tr>
      <tr><td>Pets</td><td>{{ stats.pets }}</td></tr>
      <tr><td>Photos</td><td>{{ stats.photos }}</td></tr>
      <tr><td>Active bans</td><td>{{ stats.bans }}</td></tr>
    </tbody>
  </table>
</div>
<h2>{% if sortBy == 'last_online' %}Last online players{% else %}Newest players{% endif %}</h2>
{% set filter = zeroCredits ? '&zerocredits' : '' %}
<div style="margin:10px">
  {% if hasNext %}<a class="btn btn-info" href="{{ hkPath }}?page={{ page + 1 }}{{ filter }}&sort={{ sortBy }}">Next page</a>{% endif %}
  {% if page > 0 %}<a class="btn btn-warning" href="{{ hkPath }}?page={{ page - 1 }}{{ filter }}&sort={{ sortBy }}">Go back</a>{% endif %}
  {% if zeroCredits %}
  <a class="btn btn-secondary" href="{{ hkPath }}?sort={{ sortBy }}">All players</a>
  {% else %}
  <a class="btn btn-secondary" href="{{ hkPath }}?zerocredits&sort={{ sortBy }}">Players without credits</a>
  {% endif %}
</div>
<div class="table-responsive">
  <table class="table table-striped">
    <thead>
      <tr>
        <th>ID</th><th>Name</th><th>Motto</th><th>Credits</th><th>Rank</th>
        <th><a href="{{ hkPath }}?page={{ page }}{{ filter }}&sort=last_online">Last online</a></th>
        <th><a href="{{ hkPath }}?page={{ page }}{{ filter }}&sort=created_at">Date joined</a></th>
        <th></th>
      </tr>
    </thead>
    <tbody>
      {% for player in players %}
      <tr>
        <td>{{ player.id }}</td>
        <td>{% if hk.can('users') %}<a href="{{ hkPath }}/users/edit?id={{ player.id }}">{{ player.username }}</a>{% else %}{{ player.username }}{% endif %}</td>
        <td>{{ player.motto }}</td>
        <td>{{ player.credits }}</td>
        <td>{{ player.rank }}</td>
        <td>{{ player.lastOnline | default('never') }}</td>
        <td>{{ player.createdAt }}</td>
        <td>
          {% if hk.can('transactions') %}<a href="{{ hkPath }}/transaction/lookup?query={{ player.username | urlencode }}">Transactions</a>{% endif %}
          {% if hk.can('bans') %}<a href="{{ hkPath }}/bans?username={{ player.username | urlencode }}">Ban</a>{% endif %}
        </td>
      </tr>
      {% endfor %}
    </tbody>
  </table>
</div>
{% include "housekeeping/base/footer.tpl" %}
