{% include "housekeeping/base/header.tpl" %}
<div class="row">
  <div class="col-md-6">
    <p>The full story uses BBCode ([b], [i], [u], [url=...], [img], ...). Published articles show on the news pages at once,
      scheduled ones ("go live at this date") when the publish date has passed.</p>
    <form method="post" action="{{ hkPath }}/articles/{% if article is not null and article.id > 0 %}edit{% else %}create{% endif %}">
      <input type="hidden" name="csrf" value="{{ csrfToken }}">
      {% if article is not null and article.id > 0 %}<input type="hidden" name="id" value="{{ article.id }}">{% endif %}
      <div class="form-group">
        <label>Title</label>
        <input type="text" class="form-control" name="title" maxlength="64" value="{{ article.title }}" required>
      </div>
      <div class="form-group">
        <label>Categories <i>(hold down CTRL to select more)</i></label>
        <select name="categories" class="form-control" size="{{ categories | length }}" multiple>
          {% for category in categories %}
          <option value="{{ category.id }}"{% for selected in article.categories %}{% if selected.id == category.id %} selected{% endif %}{% endfor %}>{{ category.label }}</option>
          {% endfor %}
        </select>
      </div>
      <div class="form-group">
        <label>Short story</label>
        <input type="text" class="form-control" name="shortstory" value="{{ article.shortStory }}">
      </div>
      <div class="form-group">
        <label>Full story</label>
        <textarea name="fullstory" id="fullstory" class="form-control" rows="10">{{ article.fullStory }}</textarea>
        <button type="button" class="btn btn-secondary btn-sm" onclick="previewStory()">Preview</button>
      </div>
      <div class="form-group">
        <label>Topstory image (file in c_images/Top_Story_Images/, empty = default)</label>
        <input type="text" class="form-control" name="topstory" maxlength="100" value="{{ article.topStory }}">
      </div>
      <div class="form-group">
        <label>Override topstory image (URL)</label>
        <input type="text" class="form-control" name="topstoryOverride" value="{{ article.topStoryOverride }}">
      </div>
      <div class="form-group">
        <label>Article image (URL)</label>
        <input type="text" class="form-control" name="articleimage" value="{{ article.articleImage }}">
      </div>
      <div class="form-group">
        <label><input type="checkbox" name="published" value="true"{% if article.published %} checked{% endif %}> Published</label>
      </div>
      <div class="form-group">
        <label>Publish date</label>
        <input type="datetime-local" name="datePublished" class="form-control" value="{% if article is not null %}{{ article.dateInput }}{% else %}{{ currentDate }}{% endif %}">
      </div>
      <div class="form-group">
        <label><input type="checkbox" name="futurePublished" value="true"{% if article.futurePublished %} checked{% endif %}> Go live at this date (scheduled article)</label>
      </div>
      <div class="form-group">
        <label>Override author (empty = you)</label>
        <input type="text" class="form-control" name="authorOverride" maxlength="50" value="{{ article.authorOverride }}">
      </div>
      <button type="submit" class="btn btn-info">Save Article</button>
    </form>
  </div>
  <div class="col-md-5">
    <h2>Preview</h2>
    <div id="news-preview"><i>Click "Preview" to see the full story.</i></div>
  </div>
</div>
<script>
function previewStory() {
  var xhr = new XMLHttpRequest();
  xhr.open('POST', '{{ hkPath }}/articles/preview');
  xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
  xhr.onload = function() { document.getElementById('news-preview').innerHTML = xhr.responseText; };
  xhr.send('csrf={{ csrfToken }}&body=' + encodeURIComponent(document.getElementById('fullstory').value));
}
</script>
{% include "housekeeping/base/footer.tpl" %}
