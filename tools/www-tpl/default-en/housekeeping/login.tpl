<!DOCTYPE html>
<html lang="en">
  <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, shrink-to-fit=no">
    <meta name="robots" content="noindex">
    <title>{{ site.siteName }}: Housekeeping</title>
    <link href="{{ site.staticContentPath }}/public/hk/css/bootstrap.min.css" rel="stylesheet">
    <link href="{{ site.staticContentPath }}/public/hk/css/bootstrap.login.override.css" rel="stylesheet">
  </head>
  <body>
    <div class="container">
      <h1 class="mt-1">Housekeeping</h1>
      {% include "housekeeping/base/alert.tpl" %}
      <p>Please sign in to access the housekeeping</p>
      <form class="form-signin" action="{{ site.sitePath }}/{{ site.housekeepingPath }}/login" method="post">
        <label for="inputUsername" class="sr-only">Username</label>
        <input type="text" name="hkusername" id="inputUsername" class="form-control" placeholder="Username" value="{{ playerDetails.name }}" required autofocus>
        <label for="inputPassword" class="sr-only">Password</label>
        <input type="password" name="hkpassword" id="inputPassword" class="form-control" placeholder="Password" required>
        <button class="btn btn-lg btn-primary btn-block" type="submit">Sign in</button>
      </form>
      <p><a href="{{ site.sitePath }}">Take me back to the site</a></p>
    </div>
  </body>
</html>
