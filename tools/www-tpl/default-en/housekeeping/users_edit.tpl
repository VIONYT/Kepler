{% include "housekeeping/base/header.tpl" %}
<h2>{{ player.name }} <small>(ID {{ player.id }}, rank {{ player.rank.rankId }}, {{ player.credits }} credits)</small></h2>
<p>
  {% if hk.can('transactions') %}<a href="{{ hkPath }}/transaction/lookup?query={{ player.id }}">Transactions</a> -{% endif %}
  {% if hk.can('bans') %}<a href="{{ hkPath }}/bans?username={{ player.name | urlencode }}">Ban this user</a> -{% endif %}
  <a href="{{ site.sitePath }}/home/{{ player.id }}/id">Habbo home</a>
</p>
{% if not editable %}
<div class="alert alert-warning">You cannot edit someone that has an equal or higher rank than you.</div>
{% else %}
<div class="row">
  <form class="col-md-5" method="post" action="{{ hkPath }}/users/edit">
    <input type="hidden" name="csrf" value="{{ csrfToken }}">
    <input type="hidden" name="id" value="{{ player.id }}">
    <input type="hidden" name="action" value="save">
    <div class="form-group">
      <label>Motto</label>
      <input type="text" name="motto" class="form-control" maxlength="100" value="{{ player.motto }}">
    </div>
    <div class="form-group">
      <label>Email</label>
      <input type="email" name="email" class="form-control" value="{{ email }}" required>
    </div>
    <div class="form-group">
      <label>Rank (an online user is logged out of the hotel when it changes)</label>
      <select name="rank" class="form-control">
        {% for rank in ranks %}
        <option value="{{ rank.rankId }}"{% if rank.rankId == player.rank.rankId %} selected{% endif %}>{{ rank.rankId }} - {{ rank.name }}</option>
        {% endfor %}
      </select>
    </div>
    <button type="submit" class="btn btn-info">Save User</button>
  </form>
  <form class="col-md-4" method="post" action="{{ hkPath }}/users/edit">
    <input type="hidden" name="csrf" value="{{ csrfToken }}">
    <input type="hidden" name="id" value="{{ player.id }}">
    <input type="hidden" name="action" value="credits">
    <div class="form-group">
      <label>Give credits (negative takes credits away)</label>
      <input type="number" name="amount" class="form-control" min="-1000000" max="1000000" required>
    </div>
    <button type="submit" class="btn btn-success">Change Credits</button>
  </form>
</div>
{% endif %}
{% include "housekeeping/base/footer.tpl" %}
