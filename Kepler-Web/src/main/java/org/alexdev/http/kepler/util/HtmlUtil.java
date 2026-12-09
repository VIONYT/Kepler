package org.alexdev.http.kepler.util;

public class HtmlUtil {
    /**
     * Escape user text for HTML (also inside quoted attributes): &lt; &gt; &amp; &quot; &#39;, newlines become
     * &lt;br&gt;, double spaces keep their width. Input for {@link BBCode#format}.
     *
     * @param s the text
     * @return the html
     */
    public static String escape(String s) {
        StringBuilder builder = new StringBuilder();
        boolean previousWasASpace = false;

        for (char c : s.toCharArray()) {
            if (c == ' ') {
                if (previousWasASpace) {
                    builder.append("&nbsp;");
                    previousWasASpace = false;
                    continue;
                }
                previousWasASpace = true;
            } else {
                previousWasASpace = false;
            }

            switch (c) {
                case '<' -> builder.append("&lt;");
                case '>' -> builder.append("&gt;");
                case '&' -> builder.append("&amp;");
                case '"' -> builder.append("&quot;");
                case '\'' -> builder.append("&#39;");
                case '\r' -> { }
                case '\n' -> builder.append("<br>");
                case '\t' -> builder.append("&nbsp; &nbsp; &nbsp;");
                default -> {
                    if (c < 128) {
                        builder.append(c);
                    } else {
                        builder.append("&#").append((int) c).append(";");
                    }
                }
            }
        }

        return builder.toString();
    }

    /**
     * A JSON string literal (with quotes) that is also safe inside HTML/X-JSON headers: quotes, backslashes, control
     * characters, non-ASCII and &lt; &gt; &amp; are escaped as &#92;uXXXX.
     *
     * @param s the text
     * @return the JSON string
     */
    public static String jsonString(String s) {
        StringBuilder sb = new StringBuilder("\"");

        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\' || c < 0x20 || c > 0x7e || c == '<' || c == '>' || c == '&') {
                sb.append(String.format("\\u%04x", (int) c));
            } else {
                sb.append(c);
            }
        }

        return sb.append('"').toString();
    }
}
