package org.alexdev.http.kepler.util;

import org.alexdev.kepler.util.config.GameConfiguration;

/**
 * BBCode for user text. Always call as {@code BBCode.format(HtmlUtil.escape(BBCode.normalise(text)), images)}: the
 * input must already be HTML-escaped, BBCode only adds markup. Link targets are restricted to http(s) and site paths,
 * ids to digits, so the output is safe to print with {@code | raw}.
 */
public class BBCode {
    // http(s) URL without quotes, spaces, parentheses or brackets (they would leave the attribute / url())
    // (the text is escaped: '&' only as "&amp;", so no other entity like &quot; or &rpar; can be smuggled in)
    private static final String URL_CHAR = "(?:[A-Za-z0-9._~:/?#@!$=%+,*-]|&amp;)";
    private static final String URL = "(https?://" + URL_CHAR + "+)";
    private static final String LINK = "(https?://" + URL_CHAR + "+|/" + URL_CHAR + "*)";

    public static String normalise(String message) {
        message = message.replace("\r", "\n");
        message = message.replace("[/quote]\n\n", "[/quote]");
        message = message.replace("[/quote]\n", "[/quote]");
        return message.replace("\n", "[br]");
    }

    public static String format(String message, boolean allowImages) {
        return format(message, allowImages, GameConfiguration.getInstance().getString("site.path"));
    }

    /**
     * Same as {@link #format(String, boolean)} with the site path for [habbo], [room] and [group] links.
     */
    public static String format(String message, boolean allowImages, String sitePath) {
        message = message.replaceAll("\\[b](.*?)\\[/b]", "<b>$1</b>");
        message = message.replaceAll("\\[i](.*?)\\[/i]", "<i>$1</i>");
        message = message.replaceAll("\\[u](.*?)\\[/u]", "<u>$1</u>");
        message = message.replaceAll("\\[s](.*?)\\[/s]", "<s>$1</s>");
        message = message.replaceAll("\\[strike](.*?)\\[/strike]", "<strike>$1</strike>");
        message = message.replaceAll("\\[link=" + LINK + "](.*?)\\[/link]", "<a href=\"$1\">$2</a>");
        message = message.replaceAll("\\[url=" + LINK + "](.*?)\\[/url]", "<a href=\"$1\">$2</a>");
        message = message.replaceAll("\\[color=(orange|red|yellow|green|cyan|blue|gray|black|white)](.*?)\\[/color]", "<font color=\"$1\">$2</font>");
        message = message.replaceAll("\\[color=(#[0-9a-fA-F]{6})](.*?)\\[/color]", "<font color=\"$1\">$2</font>");
        message = message.replaceAll("\\[size=small](.*?)\\[/size]", "<span style=\"font-size: 9px;\">$1</span>");
        message = message.replaceAll("\\[size=large](.*?)\\[/size]", "<span style=\"font-size: 14px;\">$1</span>");
        message = message.replaceAll("\\[code](.*?)\\[/code]", "<pre>$1</pre>");
        message = message.replaceAll("\\[habbo=(\\d+)](.*?)\\[/habbo]", "<a href=\"" + sitePath + "/home/$1/id\">$2</a>");
        message = message.replaceAll("\\[room=(\\d+)](.*?)\\[/room]", "<a onclick=\"roomForward(this, '$1', 'private'); return false;\" target=\"client\" href=\"" + sitePath + "/client?forwardId=2&amp;roomId=$1\">$2</a>");
        message = message.replaceAll("\\[group=(\\d+)](.*?)\\[/group]", "<a href=\"" + sitePath + "/groups/$1/id\">$2</a>");

        for (int i = 0; i < 10; i++) {
            message = message.replaceAll("\\[quote](.*?)\\[/quote]", "<div class=\"bbcode-quote\">$1</div>");
        }

        message = message.replace("[br]", "<br>");

        if (allowImages) {
            // alt must not contain '"<>': after escaping those only come from markup added above (e.g. [url] inside [img=])
            message = message.replaceAll("\\[img=([^\\]\"<>]*)]" + URL + "\\[/img]", "<img alt=\"$1\" src=\"$2\"/>");
            message = message.replaceAll("\\[img]" + URL + "\\[/img]", "<img src=\"$1\"/>");
            message = message.replaceAll("\\[article_images](.*?)\\[/article_images]", "<div class=\"article-images clearfix\">$1</div>");
            message = message.replaceAll("\\[article_image]" + URL + "\\[/article_image]", "<a href=\"$1\" style=\"background-image: url($1); background-position: -0px -0px\"></a>");
            message = message.replaceAll("\\[article_image x=(-?\\d+px) y=(-?\\d+px)]" + URL + "\\[/article_image]", "<a href=\"$3\" style=\"background-image: url($3); background-position: $1 $2\"></a>");
            message = message.replaceAll("\\[center](.*?)\\[/center]", "<center>$1</center>");
            message = message.replace("<br><br>", "<br>");
        }

        return message;
    }
}
