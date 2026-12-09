{% include "housekeeping/base/header.tpl" %}
<p>Transactions of a user in the past month (enter the username or user ID), or every transaction of an item.</p>
<div class="row">
  <form class="col-md-4" method="get" action="{{ hkPath }}/transaction/lookup">
    <div class="form-group">
      <label>Username or user ID</label>
      <input type="text" name="query" class="form-control" value="{{ query }}" required>
    </div>
    <button type="submit" class="btn btn-primary">Search</button>
  </form>
  <form class="col-md-4" method="get" action="{{ hkPath }}/transaction/track_item">
    <div class="form-group">
      <label>Item ID</label>
      <input type="number" name="id" class="form-control" value="{{ itemId }}" required>
    </div>
    <button type="submit" class="btn btn-primary">Track item</button>
  </form>
</div>
{% if notFound %}<div class="alert alert-warning mt-3">The user does not exist.</div>{% endif %}
{% if transactions is not null %}
<h2 class="mt-4">{% if player is not null %}Transactions of {{ player.name }}{% else %}Transactions of item {{ itemId }}{% endif %}</h2>
<div class="table-responsive">
  <table class="table table-striped">
    <thead>
      <tr>{% if player is null %}<th>User</th>{% endif %}<th>Item IDs</th><th>Catalogue ID</th><th>Description</th><th>Credits</th><th>Amount</th><th>Date</th></tr>
    </thead>
    <tbody>
      {% for transaction in transactions %}
      <tr>
        {% if player is null %}<td>{{ transaction.username }}</td>{% endif %}
        <td>{{ transaction.itemId }}</td>
        <td>{{ transaction.catalogueId }}</td>
        <td>{{ transaction.description }}</td>
        <td>{{ transaction.credits }}</td>
        <td>{{ transaction.amount }}</td>
        <td>{{ transaction.createdAt }}</td>
      </tr>
      {% else %}
      <tr><td colspan="7">No transactions found.</td></tr>
      {% endfor %}
    </tbody>
  </table>
</div>
{% endif %}
{% include "housekeeping/base/footer.tpl" %}
