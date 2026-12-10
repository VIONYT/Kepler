// java -ea -cp "<Kepler-Web dist>/lib/*" SanitizeCheck.java -> self-check of HtmlUtil.escape + BBCode.format (run by core.py)
import org.alexdev.http.kepler.util.BBCode;
import org.alexdev.http.kepler.util.HtmlUtil;

public class SanitizeCheck {
    static int fails = 0;

    static String bb(String in) {
        return BBCode.format(HtmlUtil.escape(BBCode.normalise(in)), true, "http://site");
    }

    static void ok(String name, boolean cond, String out) {
        System.out.printf("%-50s %s %s%n", name, cond ? "OK" : "FAIL", cond ? "" : out);
        if (!cond) fails++;
    }

    static void noRawHtml(String name, String in) {
        String out = bb(in);
        // allowed markup only: no event handlers, no javascript:, no unescaped quote breaking out of attributes
        boolean bad = out.matches("(?is).*<(script|iframe|svg|object|embed|style).*") || out.matches("(?is).*\\son\\w+\\s*=.*")
                || out.toLowerCase().contains("javascript:") || out.contains("\" ") && !out.matches("(?s).*<(a|img|font|span|div) [^>]*>.*");
        ok(name, !bad && !out.contains("<b onmouseover"), out);
    }

    public static void main(String[] a) {
        ok("escape", HtmlUtil.escape("<a href=\"x\" title='y'>&</a>").equals("&lt;a href=&quot;x&quot; title=&#39;y&#39;&gt;&amp;&lt;/a&gt;"), HtmlUtil.escape("<a href=\"x\" title='y'>&</a>"));
        ok("escape newline", HtmlUtil.escape("a\r\nb").equals("a<br>b"), HtmlUtil.escape("a\r\nb"));
        ok("bold", bb("[b]hi[/b]").equals("<b>hi</b>"), bb("[b]hi[/b]"));
        ok("url", bb("[url=http://a.b/c?d=1&e=2]x[/url]").equals("<a href=\"http://a.b/c?d=1&amp;e=2\">x</a>"), bb("[url=http://a.b/c?d=1&e=2]x[/url]"));
        ok("site link", bb("[url=/me]x[/url]").equals("<a href=\"/me\">x</a>"), bb("[url=/me]x[/url]"));
        ok("habbo", bb("[habbo=12]x[/habbo]").equals("<a href=\"http://site/home/12/id\">x</a>"), bb("[habbo=12]x[/habbo]"));
        ok("img", bb("[img]http://a.b/c.png[/img]").equals("<img src=\"http://a.b/c.png\"/>"), bb("[img]http://a.b/c.png[/img]"));
        ok("script stays text", bb("<script>alert(1)</script>").equals("&lt;script&gt;alert(1)&lt;/script&gt;"), bb("<script>alert(1)</script>"));
        ok("javascript url not linked", !bb("[url=javascript:alert(1)]x[/url]").contains("<a"), bb("[url=javascript:alert(1)]x[/url]"));
        ok("quote breakout not linked", !bb("[url=http://a\" onclick=\"alert(1)]x[/url]").contains("<a"), bb("[url=http://a\" onclick=\"alert(1)]x[/url]"));
        ok("entity breakout not linked", !bb("[url=http://a&quot;onclick=alert(1)]x[/url]").contains("<a"), bb("[url=http://a&quot;onclick=alert(1)]x[/url]"));
        ok("css breakout (&rpar;) not rendered", !bb("[article_image]http://a/b.png&rpar;;position:fixed[/article_image]").contains("style"),
                bb("[article_image]http://a/b.png&rpar;;position:fixed[/article_image]"));
        ok("css breakout ()) not rendered", !bb("[article_image]http://a/b.png);position:fixed[/article_image]").contains("style"),
                bb("[article_image]http://a/b.png);position:fixed[/article_image]"));
        ok("habbo id digits only", !bb("[habbo=1\" onclick=\"x]y[/habbo]").contains("<a"), bb("[habbo=1\" onclick=\"x]y[/habbo]"));
        ok("room id digits only", !bb("[room=1');alert(1);//]y[/room]").contains("<a"), bb("[room=1');alert(1);//]y[/room]"));
        ok("color whitelist", !bb("[color=red;background:url(x)]y[/color]").contains("<font"), bb("[color=red;background:url(x)]y[/color]"));
        ok("img alt quote", bb("[img=a\" onerror=\"alert(1)]http://a/b.png[/img]").contains("alt=\"a&quot; onerror=&quot;alert(1)\""),
                bb("[img=a\" onerror=\"alert(1)]http://a/b.png[/img]"));
        noRawHtml("nested tags", "[url=http://a][img]http://b/c.png\"onerror=alert(1)[/img][/url]");
        System.out.println(fails + " failure(s)");
        System.exit(fails == 0 ? 0 : 1);
    }
}
