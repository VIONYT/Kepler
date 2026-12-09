{% if session.loggedIn == false %}

<div id="overlay"></div>

<div id="header-container">
	<div id="header" class="clearfix">
		<h1><a href="{{ site.sitePath }}/"></a></h1>
       <div id="subnavi">
            <div id="subnavi-user">
                <div class="clearfix">&nbsp;</div>
                <p>
				        <a href="{{ site.sitePath }}/client" id="enter-hotel-open-medium-link" target="client" onclick="HabboClient.openOrFocus(this); return false;">Enter {{ site.siteName }} Hotel</a>
                </p>
            </div>
            <div id="subnavi-login">
                <form action="{{ site.sitePath }}/account/submit" method="post" id="login-form">
            		<input type="hidden" name="page" value="/community" />
                    <ul>
                        <li>
                            <label for="login-username" class="login-text"><b>Username</b></label>

                            <input tabindex="1" type="text" class="login-field" name="username" id="login-username" />
		                    <a href="#" id="login-submit-new-button" class="new-button" style="float: left; display:none"><b>Log in</b><i></i></a>
                            <input type="submit" id="login-submit-button" value="Log in" class="submit"/>
                        </li>
                        <li>
                            <label for="login-password" class="login-text"><b>Password</b></label>
                            <input tabindex="2" type="password" class="login-field" name="password" id="login-password" />
                        </li>
                    </ul>
                </form>
                <div id="subnavi-login-help" class="clearfix">
                    <ul>
                    	<li class="register"><a href="{{ site.sitePath }}/register"><span>Register</span></a></li>

                    </ul>
                </div>

            </div>
        </div>
		<script type="text/javascript">
			LoginFormUI.init();
		</script> 
		<ul id="navi">
			<li id="tab-register-now"><a href="{{ site.sitePath }}/register">Register now!</a><span></span></li>
			{% if session.currentPage == "community" %}
			<li class="selected">
				<strong>Community</strong>			<span></span>
			</li>
			{% else %}
			<li>
				<a href="{{ site.sitePath }}/community">Community</a>			<span></span>
			</li>
			{% endif %}
			{% if session.currentPage == "news" %}
			<li class="selected">
				<strong>News</strong>			<span></span>
			</li>
			{% else %}
			<li>
				<a href="{{ site.sitePath }}/articles">News</a>			<span></span>
			</li>
			{% endif %}
			{% if session.currentPage == "credits" %}
			<li class="selected">
				<strong>Coins</strong>			<span></span>
			</li>
			{% else %}
			<li>
				<a href="{{ site.sitePath }}/credits">Coins</a>			<span></span>
			</li>
			{% endif %}
			{% if session.currentPage == "games" %}
			<li class="selected">
				<strong>Games</strong>			<span></span>
			</li>
			{% else %}
			<li>
				<a href="{{ site.sitePath }}/games">Games</a>			<span></span>
			</li>
			{% endif %}
			
			
		</ul>

        <div id="habbos-online"><div class="rounded"><span>{{ site.formattedUsersOnline }} {{ site.siteName }}s online</span></div></div>
	</div>
</div>

{% else %}

<div id="overlay"></div>
<div id="header-container">
	<div id="header" class="clearfix">
		<h1><a href="{{ site.sitePath }}/"></a></h1>
       <div id="subnavi">
			<div id="subnavi-user">
				<ul>
					<li id="myfriends"><a href="#"><span>My Friends</span></a><span class="r"></span></li>
					<li id="mygroups"><a href="#"><span>My Groups</span></a><span class="r"></span></li>
					<li id="myrooms"><a href="#"><span>My Rooms</span></a><span class="r"></span></li>
				</ul>
				 {% if site.serverOnline %}
				<a href="{{ site.sitePath }}/client" id="enter-hotel-open-medium-link" target="client" onclick="HabboClient.openOrFocus(this); return false;">Enter {{ site.siteName }}</a>
				                        {% else %}
                        <div id="hotel-closed-medium">{{ site.siteName }} is offline</div> 
                        {% endif %}
			</div>
								
												


            <div id="subnavi-search">
                <div id="subnavi-search-upper">
                <ul id="subnavi-search-links">
					<li><a href="{{ site.sitePath }}/help">Help</a></li>
					<li><a href="{{ site.sitePath }}/profile">Settings</a></li>
					<li><form action="{{ site.sitePath }}/account/logout" method="post" style="display: inline; margin: 0"><input type="submit" value="Sign Out" class="userlink" style="background: none; border: 0; padding: 0; color: inherit; font: inherit; text-decoration: underline; cursor: pointer" /></form></li>
				</ul>
                </div>
            </div>
        </div>
		<ul id="navi">
			{% if session.currentPage == "me" %}
			<li class="selected">
				<strong>{{ playerDetails.getName() }} </strong>			<span></span>
			</li>
			{% else %}
			<li>
				<a href="{{ site.sitePath }}/me">{{ playerDetails.getName() }}</a>			<span></span>
			</li>
			{% endif %}
			{% if session.currentPage == "community" %}
			<li class="selected">
				<strong>Community</strong>			<span></span>
			</li>
			{% else %}
			<li>
				<a href="{{ site.sitePath }}/community">Community</a>			<span></span>
			</li>
			{% endif %}
			{% if session.currentPage == "news" %}
			<li class="selected">
				<strong>News</strong>			<span></span>
			</li>
			{% else %}
			<li>
				<a href="{{ site.sitePath }}/articles">News</a>			<span></span>
			</li>
			{% endif %}
			{% if session.currentPage == "credits" %}
			<li class="selected">
				<strong>Coins</strong>			<span></span>
			</li>
			{% else %}
			<li>
				<a href="{{ site.sitePath }}/credits">Coins</a>			<span></span>
			</li>
			{% endif %}
			{% if session.currentPage == "games" %}
			<li class="selected">
				<strong>Games</strong>			<span></span>
			</li>
			{% else %}
			<li>
				<a href="{{ site.sitePath }}/games">Games</a>			<span></span>
			</li>
			{% endif %}
			{% if playerDetails.getRank().getRankId() >= gameConfig.getInteger("housekeeping.min.rank") %}
			<li id="tab-register-now"><a href="{{ site.sitePath }}/{{ site.housekeepingPath }}">Housekeeping</a><span></span></li>
			{% endif %}
			
			
		</ul>

        <div id="habbos-online"><div class="rounded"><span>{{ site.formattedUsersOnline }} {{ site.siteName }}s online</span></div></div>
	</div>
</div>

{% endif %}
