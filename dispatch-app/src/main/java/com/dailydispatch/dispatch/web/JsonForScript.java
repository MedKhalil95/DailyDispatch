package com.dailydispatch.dispatch.web;

/**
 * Makes a JSON string safe to drop into an inline {@code <script>} block.
 *
 * <p>JSON is valid JavaScript, but an inline script is also HTML: a value containing
 * {@code </script>} (or {@code <!--}) would end the block early and let an attacker inject
 * markup. Escaping {@code <}, {@code >} and {@code &} as unicode escapes keeps the JSON
 * identical when parsed but inert for the HTML parser; U+2028/U+2029 are escaped
 * because older JavaScript engines treat them as line terminators inside string literals.
 * This is what Jinja's {@code |tojson} filter did in the old templates.
 */
public final class JsonForScript {

    private JsonForScript() {}

    public static String escape(String json) {
        StringBuilder out = new StringBuilder(json.length() + 16);
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            switch (c) {
                case '<' -> out.append("\\u003c");
                case '>' -> out.append("\\u003e");
                case '&' -> out.append("\\u0026");
                case '\u2028' -> out.append("\\u2028");
                case '\u2029' -> out.append("\\u2029");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
