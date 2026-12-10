{% include "housekeeping/base/header.tpl" %}
<p>The hotel shows the image of a random enabled ad of the room (clicking it opens the link). Changes reach the game server at once (RCON).</p>
<div class="table-responsive">
  <table class="table table-striped">
    <thead><tr><th>ID</th><th>Room ID</th><th>Image URL</th><th>Link URL</th><th>Enabled</th><th></th></tr></thead>
    <tbody>
      {% for ad in roomAds %}
      <tr>
        <td>{{ ad.id }}</td>
        <td><input form="ad-{{ ad.id }}" type="number" name="roomid" class="form-control" value="{{ ad.roomId }}"> {{ ad.roomName | default('(room does not exist)') }}</td>
        <td><input form="ad-{{ ad.id }}" type="text" name="image" class="form-control" value="{{ ad.image }}"></td>
        <td><input form="ad-{{ ad.id }}" type="text" name="url" class="form-control" value="{{ ad.url }}"></td>
        <td><input form="ad-{{ ad.id }}" type="checkbox" name="enabled" value="true"{% if ad.enabled %} checked{% endif %}>{% if ad.loadingAd %} (loading ad, not used by v14){% endif %}</td>
        <td>
          <form method="post" action="{{ hkPath }}/room_ads/save" id="ad-{{ ad.id }}" style="display:inline">
            <input type="hidden" name="csrf" value="{{ csrfToken }}">
            <input type="hidden" name="id" value="{{ ad.id }}">
            <button type="submit" class="btn btn-info btn-sm">Save</button>
          </form>
          <form method="post" action="{{ hkPath }}/room_ads/delete" style="display:inline" onsubmit="return confirm('Delete this ad?');">
            <input type="hidden" name="csrf" value="{{ csrfToken }}">
            <input type="hidden" name="id" value="{{ ad.id }}">
            <button type="submit" class="btn btn-danger btn-sm">Delete</button>
          </form>
        </td>
      </tr>
      {% else %}
      <tr><td colspan="6">There are no room ads.</td></tr>
      {% endfor %}
    </tbody>
  </table>
</div>
<h2>Create room ad</h2>
<form class="col-md-6" method="post" action="{{ hkPath }}/room_ads/create">
  <input type="hidden" name="csrf" value="{{ csrfToken }}">
  <div class="form-group"><label>Room ID</label><input type="number" name="roomid" class="form-control" required></div>
  <div class="form-group"><label>Image URL</label><input type="text" name="image" class="form-control" placeholder="https://..." required></div>
  <div class="form-group"><label>Link URL (optional)</label><input type="text" name="url" class="form-control" placeholder="https://..."></div>
  <div class="form-group"><label><input type="checkbox" name="enabled" value="true" checked> Enabled</label></div>
  <button type="submit" class="btn btn-info">Create</button>
</form>
{% include "housekeeping/base/footer.tpl" %}
