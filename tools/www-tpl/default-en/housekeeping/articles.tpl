{% include "housekeeping/base/header.tpl" %}
<p>The most recent articles of the news pages (drafts included). Moderators can change their own articles, administrators all.</p>
<p><a href="{{ hkPath }}/articles/create" class="btn btn-danger">New News Article</a></p>
<div class="table-responsive">
  <table class="table table-striped">
    <thead>
      <tr><th>Title</th><th>Author</th><th>Short story</th><th>Date</th><th>Status</th><th></th></tr>
    </thead>
    <tbody>
      {% for article in articles %}
      <tr>
        <td><a href="{{ site.sitePath }}/articles/{{ article.url }}">{{ article.title }}</a></td>
        <td>{{ article.author }}</td>
        <td>{{ article.shortStory }}</td>
        <td>{{ article.date }}</td>
        <td>{% if article.published %}Published{% elseif article.futurePublished %}Scheduled{% else %}Draft{% endif %}</td>
        <td>
          {% if article.authorId == hk.user.id or hk.can('articles/any') %}
          <a href="{{ hkPath }}/articles/edit?id={{ article.id }}" class="btn btn-primary">Edit</a>
          <form method="post" action="{{ hkPath }}/articles/delete" style="display:inline" onsubmit="return confirm('Delete this article?');">
            <input type="hidden" name="csrf" value="{{ csrfToken }}">
            <input type="hidden" name="id" value="{{ article.id }}">
            <button type="submit" class="btn btn-danger">Delete</button>
          </form>
          {% endif %}
        </td>
      </tr>
      {% endfor %}
    </tbody>
  </table>
</div>
{% include "housekeeping/base/footer.tpl" %}
