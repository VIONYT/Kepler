<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Transitional//EN"
        "http://www.w3.org/TR/xhtml1/DTD/xhtml1-transitional.dtd">
<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="en" lang="en">
<head>
	<meta http-equiv="content-type" content="text/html; charset=utf-8" />
	<title>{{ site.siteName }}: Register </title>

    <link rel="shortcut icon" href="{{ site.staticContentPath }}/web-gallery/v2/favicon.ico" type="image/vnd.microsoft.icon" />
<script src="{{ site.staticContentPath }}/web-gallery/static/js/libs2.js" type="text/javascript"></script>
<script src="{{ site.staticContentPath }}/web-gallery/static/js/visual.js" type="text/javascript"></script>
<script src="{{ site.staticContentPath }}/web-gallery/static/js/libs.js" type="text/javascript"></script>
<script src="{{ site.staticContentPath }}/web-gallery/static/js/common.js" type="text/javascript"></script>
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/style.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/buttons.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/boxes.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/process.css" type="text/css" />
<link rel="stylesheet" href="{{ site.staticContentPath }}/web-gallery/v2/styles/registration.css" type="text/css" />

<script type="text/javascript">
document.habboLoggedIn = false;
var habboName = null;
var habboReqPath = "{{ site.sitePath }}";
var habboStaticFilePath = "{{ site.staticContentPath }}/web-gallery";
window.name = "habboMain";
</script>
<meta name="build" content="HavanaWeb" />
</head>
<body id="register" class="process-template secure-page">

<div id="overlay"></div>

<div id="container">
	<div class="cbb process-template-box clearfix">
		<div id="content">
			{% include "base/frontpage_header.tpl" %}
			<div id="process-content">
			<div id="column1" class="column">
			<div class="habblet-container ">
	    <form method="post" action="{{ site.sitePath }}/register" id="registerform" autocomplete="off">
		{% if errors.form is not empty %}
	        <div class="register-error"><div class="rounded rounded-red">{{ errors.form }}</div></div>
		{% elseif errors is not empty %}
	        <div class="register-error"><div class="rounded rounded-red">Sorry, registration failed. Please check the information you gave in the red boxes.</div></div>
		{% endif %}

        <div id="register-column-left">
            <div id="register-avatar-editor-title">
                <h2 class="heading"><span class="numbering white">1.</span>Create Your {{ site.siteName }}</h2>
            </div>

            <div id="avatar-error-box">
			{% if errors.gender is not empty %}<div class="register-error"><div class="rounded rounded-red">{{ errors.gender }}</div></div>{% endif %}
            </div>
            <div id="register-avatar-editor">
                <div class="register-avatars clearfix">
	                <label class="register-avatar"><img src="{{ site.staticContentPath }}/images/boy.png" alt="Boy" /><br />
	                    <input type="radio" name="bean.gender" value="M" {% if values.gender != "F" %}checked="checked" {% endif %}/> Boy</label>
	                <label class="register-avatar"><img src="{{ site.staticContentPath }}/images/girl.png" alt="Girl" /><br />
	                    <input type="radio" name="bean.gender" value="F" {% if values.gender == "F" %}checked="checked" {% endif %}/> Girl</label>
                </div>
                <p>You can change your look in the hotel any time.</p>
            </div>
        </div>

	        <div id="register-column-right">
            <div id="register-section-2">
                <div class="rounded rounded-blue">
                    <h2 class="heading"><span class="numbering white">2.</span>CHOOSE YOUR NAME</h2>

                    <fieldset id="register-fieldset-name">
	                    <div class="register-label white"><label for="register-name">{{ site.siteName }} name</label></div>
		                <input type="text" name="bean.avatarName" id="register-name" class="register-text" value="{{ values.name }}" size="25" maxlength="16" />
                    </fieldset>
                    <div id="name-error-box">
			{% if errors.name is not empty %}<div class="register-error"><div class="rounded rounded-red">{{ errors.name }}</div></div>{% endif %}
                    </div>
                </div>
            </div>
            <div id="register-section-3">
	            <div class="cbb clearfix gray">
    	            <h2 class="title heading"><span class="numbering white">3.</span>Your Details</h2>
    		        <div class="box-content">
                        <fieldset id="register-fieldset-password">
	                        <div class="register-label"><label for="register-password">My password will be:</label></div>
	                        <div class="register-label"><input type="password" name="password" id="register-password" class="register-text" size="25" maxlength="32" value="" /></div>
	                        <div class="register-label"><label for="register-password2">Confirm password</label></div>
	                        <div class="register-label"><input type="password" name="retypedPassword" id="register-password2" class="register-text" size="25" maxlength="32" value="" /></div>
                        </fieldset>
                        <div id="password-error-box">
			{% if errors.password is not empty %}<div class="register-error"><div class="rounded rounded-red">{{ errors.password }}</div></div>{% endif %}
                        </div>

                        <fieldset>
	                        <div class="register-label"><label for="bean_day">I was born on:</label></div>
	                        <div id="register-birthday">
	                            <select name="bean.day" id="bean_day" class="dateselector"><option value="">Day</option>{% for day in range(1, 31) %}<option value="{{ day }}"{% if values.day == (day ~ '') %} selected="selected"{% endif %}>{{ day }}</option>{% endfor %}</select>
	                            <select name="bean.month" id="bean_month" class="dateselector"><option value="">Month</option>{% for month in ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"] %}<option value="{{ loop.index + 1 }}"{% if values.month == ((loop.index + 1) ~ '') %} selected="selected"{% endif %}>{{ month }}</option>{% endfor %}</select>
	                            <select name="bean.year" id="bean_year" class="dateselector"><option value="">Year</option>{% for year in years %}<option value="{{ year }}"{% if values.year == (year ~ '') %} selected="selected"{% endif %}>{{ year }}</option>{% endfor %}</select>
	                        </div>
                        </fieldset>
                        <div id="birthday-error-box">
			{% if errors.birthday is not empty %}<div class="register-error"><div class="rounded rounded-red">{{ errors.birthday }}</div></div>{% endif %}
                        </div>

                        <fieldset>
	                        <div class="register-label"><label for="register-email">And my email address is:</label></div>
	                        <div class="register-label"><input type="text" name="bean.email" id="register-email" class="register-text" value="{{ values.email }}" size="25" maxlength="48" /></div>
	                        <div class="register-label"><label for="register-email2">Retype your email address</label></div>
	                        <div class="register-label"><input type="text" name="bean.retypedEmail" id="register-email2" class="register-text" value="" size="25" maxlength="48" /></div>
                        </fieldset>
                        <div id="email-error-box">
			{% if errors.email is not empty %}<div class="register-error"><div class="rounded rounded-red">{{ errors.email }}</div></div>{% endif %}
                        </div>

			{% if captchaEnabled %}
                        <fieldset id="register-fieldset-captcha">
	                        <div class="register-label"><img id="captcha" src="{{ site.sitePath }}/captcha.jpg?t={{ captchaTime }}" alt="Security code" width="200" height="50" /></div>
	                        <div class="register-label"><label for="recaptcha_response_field">Type in the security code shown in the image above</label></div>
	                        <div id="captcha_response"><input type="text" name="bean.captchaResponse" id="recaptcha_response_field" class="register-text" value="" size="25" maxlength="10" autocomplete="off" /></div>
                        </fieldset>
                        <div id="captcha-error-box">
			{% if errors.captcha is not empty %}<div class="register-error"><div class="rounded rounded-red">{{ errors.captcha }}</div></div>{% endif %}
                        </div>
			{% endif %}

                        <fieldset id="register-fieldset-terms">
                            <div class="rounded rounded-darkgray" id="register-terms">
	                            <div id="register-terms-content">
                                    <p class="last">
                                        <input type="checkbox" name="bean.termsOfServiceSelection" id="register-terms-check" value="true" />
                                        <label for="register-terms-check">I confirm that I have read and accept the Terms of Use and Privacy Policy of {{ site.siteName }}.</label>
                                    </p>
                                </div>
                            </div>
                        </fieldset>
                        <div id="terms-error-box">
			{% if errors.terms is not empty %}<div class="register-error"><div class="rounded rounded-red">{{ errors.terms }}</div></div>{% endif %}
                        </div>
		            </div>
	            </div>
	        </div>

            <div id="register-buttons">
                <input type="submit" value="Continue" class="continue" id="register-button-continue" />
                <a href="{{ site.sitePath }}/" class="cancel">Exit registration</a>
            </div>
	        </div>
    </form>
<script type="text/javascript">
// Name check habblet: show the server's answer while typing the form (the form is checked again on submit)
document.getElementById("register-name").onchange = function() {
    var request = new XMLHttpRequest();
    request.open("POST", "{{ site.sitePath }}/habblet/ajax/namecheck");
    request.setRequestHeader("Content-Type", "application/x-www-form-urlencoded");
    request.onload = function() {
        var message = JSON.parse(request.responseText).registration_name;
        var box = document.getElementById("name-error-box");
        box.textContent = message;
        box.className = message ? "register-error" : "";
    };
    request.send("name=" + encodeURIComponent(this.value));
};
</script>
			</div>
			</div>
			</div>
		</div>
	</div>
</div>

{% include "base/footer.tpl" %}

</body>
</html>
