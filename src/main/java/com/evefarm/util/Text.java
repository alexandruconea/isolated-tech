package com.evefarm.util;

import java.util.List;
import java.util.Locale;

public final class Text {

    private static final String HTML = "<html>";
    private static final int LONGEST_SNIPPET = 200;

    public static String escapeHtml(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    public static String neverHtml(String text) {
        return text != null && text.regionMatches(true, 0, HTML, 0, HTML.length()) ? " " + text : text;
    }

    public static String snippet(String text) {
        String oneLine = text == null ? "" : text.replaceAll("\\s+", " ").strip();
        return oneLine.length() <= LONGEST_SNIPPET ? oneLine : oneLine.substring(0, LONGEST_SNIPPET) + "...";
    }

    public static String count(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    public static String count(long value, String one) {
        return count(value) + " " + (value == 1 ? one : many(one));
    }

    public static String many(String one) {
        int of = one.indexOf(" of ");
        if (of > 0) {
            return many(one.substring(0, of)) + one.substring(of);
        }
        if (one.matches(".*[^aeiou]y")) {
            return one.substring(0, one.length() - 1) + "ies";
        }
        return one + (one.endsWith("s") ? "es" : "s");
    }

    public static String listed(List<String> names) {
        return names.size() < 2 ? String.join("", names)
                : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
    }

    public static String titleCase(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        for (String word : identifier.replaceAll("([a-z])([A-Z])", "$1 $2").split("[_ ]")) {
            if (word.isEmpty()) {
                continue;
            }
            if (result.length() > 0) {
                result.append(' ');
            }
            result.append(word.substring(0, 1).toUpperCase(Locale.US)).append(word.substring(1));
        }
        return result.toString();
    }

    private Text() {
    }
}
