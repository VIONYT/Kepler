<!DOCTYPE html>
<html lang="en">
  <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, shrink-to-fit=no">
    <meta name="robots" content="noindex">
    <title>{{ site.siteName }}: {{ pageName }}</title>
    <link href="{{ site.staticContentPath }}/public/hk/css/bootstrap.min.css" rel="stylesheet">
    <link href="{{ site.staticContentPath }}/public/hk/css/simple-sidebar.css" rel="stylesheet">
  </head>
  <body>
  <div class="d-flex" id="wrapper">
    <div class="bg-light border-right" id="sidebar-wrapper">
      <div class="sidebar-heading">{{ site.siteName }} Housekeeping</div>
      <div class="list-group list-group-flush">
        <a href="{{ hkPath }}" class="list-group-item list-group-item-action{% if pageName == 'Dashboard' %} active{% endif %}">Dashboard</a>
        {% if hk.can('articles') %}<a href="{{ hkPath }}/articles" class="list-group-item list-group-item-action">News Articles</a>{% endif %}
        {% if hk.can('bans') %}<a href="{{ hkPath }}/bans" class="list-group-item list-group-item-action">Ban Management</a>{% endif %}
        {% if hk.can('transactions') %}<a href="{{ hkPath }}/transaction/lookup" class="list-group-item list-group-item-action">Transaction Lookup</a>{% endif %}
        {% if hk.can('users') %}<a href="{{ hkPath }}/users/search" class="list-group-item list-group-item-action">Search Users</a>{% endif %}
        {% if hk.can('room_ads') %}<a href="{{ hkPath }}/room_ads" class="list-group-item list-group-item-action">Room Advertisements</a>{% endif %}
        {% if hk.can('room_badges') %}<a href="{{ hkPath }}/room_badges" class="list-group-item list-group-item-action">Room Badges</a>{% endif %}
        {% if hk.can('configuration') %}<a href="{{ hkPath }}/configurations" class="list-group-item list-group-item-action">Configurations</a>{% endif %}
      </div>
    </div>
    <div id="page-content-wrapper">
      <nav class="navbar navbar-light bg-light border-bottom">
        <span class="navbar-text">Logged in as {{ hk.user.name }}</span>
        <span>
          <a class="btn btn-link" href="{{ site.sitePath }}/me">Back to the site</a>
          <form method="post" action="{{ hkPath }}/logout" style="display:inline">
            <input type="hidden" name="csrf" value="{{ csrfToken }}">
            <button type="submit" class="btn btn-secondary btn-sm">Logout</button>
          </form>
        </span>
      </nav>
      <div class="container-fluid">
      <h1 class="mt-4">{{ pageName }}</h1>
      {% include "housekeeping/base/alert.tpl" %}
