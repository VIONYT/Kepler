{% include "housekeeping/base/header.tpl" %}
<p>Users get the badge when they enter the room. Changes reach the game server at once (RCON).</p>
<div class="table-responsive">
  <table class="table table-striped">
    <thead><tr><th>Room</th><th>Badge</th><th></th></tr></thead>
    <tbody>
      {% for roomBadge in roomBadges %}
      <tr>
        <td>{{ roomBadge.roomId }} - {{ roomBadge.roomName | default('(room does not exist)') }}</td>
        <td>{{ roomBadge.badge }}</td>
        <td>
          <form method="post" action="{{ hkPath }}/room_badges/delete" onsubmit="return confirm('Delete this room badge?');">
            <input type="hidden" name="csrf" value="{{ csrfToken }}">
            <input type="hidden" name="roomid" value="{{ roomBadge.roomId }}">
            <input type="hidden" name="badge" value="{{ roomBadge.badge }}">
            <button type="submit" class="btn btn-danger btn-sm">Delete</button>
          </form>
        </td>
      </tr>
      {% else %}
      <tr><td colspan="3">There are no room entry badges.</td></tr>
      {% endfor %}
    </tbody>
  </table>
</div>
<h2>Create room entry badge</h2>
<form class="col-md-6" method="post" action="{{ hkPath }}/room_badges/create">
  <input type="hidden" name="csrf" value="{{ csrfToken }}">
  <div class="form-group"><label>Room ID</label><input type="number" name="roomid" class="form-control" required></div>
  <div class="form-group"><label>Badge code</label><input type="text" name="badge" class="form-control" maxlength="15" required></div>
  <button type="submit" class="btn btn-info">Create</button>
</form>
{% include "housekeeping/base/footer.tpl" %}
