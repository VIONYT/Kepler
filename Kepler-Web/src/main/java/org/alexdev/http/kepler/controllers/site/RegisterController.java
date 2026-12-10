package org.alexdev.http.kepler.controllers.site;

import io.netty.handler.codec.http.HttpResponseStatus;
import org.alexdev.duckhttpd.response.ResponseBuilder;
import org.alexdev.duckhttpd.server.connection.WebConnection;
import org.alexdev.http.kepler.dao.SiteDao;
import org.alexdev.http.kepler.util.Captcha;
import org.alexdev.http.kepler.util.SessionUtil;
import org.alexdev.kepler.dao.mysql.BanDao;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.ban.BanType;
import org.alexdev.kepler.game.player.PlayerManager;
import org.alexdev.kepler.messages.incoming.register.APPROVENAME;
import org.alexdev.kepler.util.config.GameConfiguration;
import org.apache.commons.validator.routines.EmailValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Registration: v14 account with a default figure (male/female), the look is changed later in the hotel.
 */
public class RegisterController {
    private static final Logger log = LoggerFactory.getLogger(RegisterController.class);

    private static final String CAPTCHA_TEXT = "captcha-text";
    private static final String DEFAULT_FIGURE = "1000118001270012900121001";
    private static final int MAX_EMAIL_LENGTH = 48;

    /**
     * GET: registration form. POST: create the account, log in and go to /me, or show the form with the errors.
     */
    public static void register(WebConnection webConnection) throws Exception {
        if (webConnection.session().getBoolean(SessionUtil.LOGGED_IN)) {
            webConnection.redirect("/me");
            return;
        }

        if (GameConfiguration.getInstance().getBoolean("registration.disabled")) {
            webConnection.template("register_disabled").render();
            return;
        }

        boolean captchaEnabled = GameConfiguration.getInstance().getBoolean("registration.captcha");
        Map<String, String> errors = new HashMap<>();
        Map<String, String> values = new HashMap<>();

        if (SessionUtil.isPost(webConnection)) {
            var ipBan = BanDao.hasBan(BanType.IP_ADDRESS, SessionUtil.getIpAddress(webConnection));

            if (ipBan != null) {
                AccountController.showBanned(webConnection, ipBan);
                return;
            }

            String name = field(webConnection, "bean.avatarName");
            String password = SessionUtil.getRawPost(webConnection, "password");
            String email = field(webConnection, "bean.email");
            String gender = field(webConnection, "bean.gender");
            String birthday = getBirthday(field(webConnection, "bean.day"), field(webConnection, "bean.month"), field(webConnection, "bean.year"));

            values.put("name", name);
            values.put("email", email);
            values.put("gender", gender);
            values.put("day", field(webConnection, "bean.day"));
            values.put("month", field(webConnection, "bean.month"));
            values.put("year", field(webConnection, "bean.year"));

            String nameError = getNameError(name);

            if (nameError != null) {
                errors.put("name", nameError);
            }

            String passwordError = getPasswordError(name, password, SessionUtil.getRawPost(webConnection, "retypedPassword"));

            if (passwordError != null) {
                errors.put("password", passwordError);
            }

            if (birthday == null) {
                errors.put("birthday", "Please enter a valid date of birth.");
            }

            if (email.length() > MAX_EMAIL_LENGTH || !EmailValidator.getInstance().isValid(email)) {
                errors.put("email", "Please enter a valid email address.");
            } else if (!email.equals(field(webConnection, "bean.retypedEmail"))) {
                errors.put("email", "The email addresses don't match.");
            } // a taken email is only reported by createAccount, after the captcha was solved (no email lookup)

            if (!gender.equals("M") && !gender.equals("F")) {
                errors.put("gender", "Please choose a boy or a girl.");
            }

            if (!field(webConnection, "bean.termsOfServiceSelection").equals("true")) {
                errors.put("terms", "Please accept the terms of use.");
            }

            if (captchaEnabled) {
                // One try per image: the code is cleared before it is compared (set to "", not deleted: duckHTTPD
                // does not rewrite a session file whose data became empty, so a deleted code would come back)
                String captcha = webConnection.session().getString(CAPTCHA_TEXT);
                webConnection.session().set(CAPTCHA_TEXT, "");

                if (captcha == null || captcha.isEmpty() || !captcha.equalsIgnoreCase(field(webConnection, "bean.captchaResponse"))) {
                    errors.put("captcha", "The code that you filled in isn't right, please try again.");
                }
            }

            if (errors.isEmpty()) {
                int userId = createAccount(name, password, gender, email, birthday, errors);

                if (userId > 0) {
                    SessionUtil.logIpAddress(webConnection, userId); // the server checks IP bans against this log
                    SessionUtil.login(webConnection, userId);
                    webConnection.redirect("/me");
                    return;
                }
            }
        }

        List<Integer> years = new ArrayList<>();

        for (int year = LocalDate.now().getYear(); year >= 1900; year--) {
            years.add(year);
        }

        var template = webConnection.template("register");
        template.set("errors", errors);
        template.set("values", values);
        template.set("years", years);
        template.set("captchaEnabled", captchaEnabled);
        template.set("captchaTime", System.currentTimeMillis());
        template.render();
    }

    /**
     * Insert the user. The name and email are checked again just before the insert.
     *
     * @return the new user id, or -1 with the reason in errors
     */
    private static int createAccount(String name, String password, String gender, String email, String birthday, Map<String, String> errors) {
        String figure = GameConfiguration.getInstance().getString(gender.equals("F") ? "registration.figure.female" : "registration.figure.male");

        if (figure == null || !figure.matches("\\d{25}")) {
            log.error("Setting registration.figure.{} is not a 25 digit v14 figure, using the default figure", gender.equals("F") ? "female" : "male");
            figure = DEFAULT_FIGURE;
        }

        String hashedPassword = PlayerManager.getInstance().createPassword(password);

        String nameError = getNameError(name);

        if (nameError != null) {
            errors.put("name", nameError);
            return -1;
        }

        // shortcut: users.email has no unique key (old and in-game accounts may share one, it is not used to log in), so
        // two registrations with the same email at the same moment can both succeed; add a key after cleaning up if it matters
        if (SiteDao.emailExists(email)) {
            errors.put("email", "The email entered is already used by someone else.");
            return -1;
        }

        // the unique key users.username decides when the name was taken after the check above (website or hotel)
        if (!PlayerDao.register(name, hashedPassword, figure, gender, email, birthday)) {
            if (PlayerDao.getId(name) > 0) {
                errors.put("name", "A user with this name already exists.");
            } else {
                errors.put("form", "Sorry, registration failed. Please try again later.");
            }

            return -1;
        }

        int userId = PlayerDao.getId(name);

        if (userId <= 0) {
            errors.put("form", "Sorry, registration failed. Please try again later.");
        } else {
            PlayerDao.clearSSOTicket(userId); // register() stores '', which an empty SSO ticket would match
        }

        return userId;
    }

    /**
     * Captcha image; the code is stored in the session until the next registration attempt.
     */
    public static void captcha(WebConnection webConnection) throws Exception {
        String text = Captcha.generateText(6);
        webConnection.session().set(CAPTCHA_TEXT, text);

        var response = ResponseBuilder.create(HttpResponseStatus.OK, "image/png", Captcha.generateImage(text));
        response.headers().set("Cache-Control", "no-store");
        webConnection.send(response);
    }

    /**
     * Name check habblet (POST name): X-JSON {"registration_name": "error message or empty"}.
     */
    public static void nameCheck(WebConnection webConnection) {
        String nameError = getNameError(field(webConnection, "name"));
        String json = "{\"registration_name\":\"" + (nameError == null ? "" : nameError) + "\"}";

        var response = ResponseBuilder.create("application/json", json);
        response.headers().set("X-JSON", json);
        webConnection.send(response);
    }

    /**
     * The game server's name rules (APPROVENAME, used by the v14 in-game registration). Messages contain no
     * quotes or user input (they go into JSON).
     *
     * @return the error message, or null if the name can be registered
     */
    private static String getNameError(String name) {
        // APPROVENAME compares the lowercased name, and U+212A (Kelvin sign) lowercases to "k"; the client only sends ASCII
        if (!name.matches("[A-Za-z0-9\\-+=?!@:.,$]*")) {
            return "This name is not allowed. You can use letters, numbers and the characters -+=?!@:.,$";
        }

        return switch (APPROVENAME.getNameCheckCode(name)) {
            case 0 -> null;
            case 1 -> "The name you have chosen is too long (16 characters at most).";
            case 2 -> "Please enter a name.";
            case 4 -> "A user with this name already exists.";
            default -> "This name is not allowed. You can use letters, numbers and the characters -+=?!@:.,$";
        };
    }

    /**
     * Password rules of the Havana registration (6 or more characters, letters and numbers), at most 32.
     *
     * @return the error message, or null if valid
     */
    static String getPasswordError(String name, String password, String retypedPassword) {
        if (password.length() < 6) {
            return "Your password should be at least six characters long.";
        } else if (password.length() > 32) {
            return "Your password can be 32 characters at most.";
        } else if (!password.matches("(?s).*\\p{L}.*")) {
            return "You need to have at least one letter in your password.";
        } else if (!password.matches("(?s).*[^\\p{L}].*")) {
            return "You need to have at least one number or special character in your password.";
        } else if (password.equalsIgnoreCase(name)) {
            return "Your password can't be your name.";
        } else if (!password.equals(retypedPassword)) {
            return "Your passwords do not match, please try again.";
        }

        return null;
    }

    /**
     * Date of birth in the format of the v14 client (users.birthday, checked by the in-game account settings).
     *
     * @return DD.MM.YYYY, or null if no valid past date
     */
    static String getBirthday(String day, String month, String year) {
        try {
            LocalDate date = LocalDate.of(Integer.parseInt(year), Integer.parseInt(month), Integer.parseInt(day));

            if (date.getYear() < 1900 || date.isAfter(LocalDate.now())) {
                return null;
            }

            return String.format("%02d.%02d.%04d", date.getDayOfMonth(), date.getMonthValue(), date.getYear());
        } catch (NumberFormatException | DateTimeException e) {
            return null;
        }
    }

    private static String field(WebConnection webConnection, String key) {
        String value = webConnection.post().getString(key);
        return value == null ? "" : value.trim();
    }
}
