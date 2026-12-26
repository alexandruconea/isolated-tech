package com.evefarm.service;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AggroLineParser {

    record Attack(String attacker, boolean player) {
    }

    private static final Pattern LOG_LINE = Pattern.compile("^\\[ (.+?) \\] \\(([a-zA-Z]+)\\) (.*)$");
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    private static final Pattern DAMAGE_FROM = Pattern.compile("^\\d+ from (.+?) - \\S.*$");
    private static final Pattern MISSES_YOU = Pattern.compile("^(.+?) misses you completely\\b.*$");
    private static final Pattern WARP_ATTEMPT =
            Pattern.compile("^Warp (?:scramble|disruption) attempt from (.+?) to\\s*you!?$");
    private static final Pattern JAMMED = Pattern.compile("^You're jammed by (.+?) - \\S.*$");
    private static final Pattern ENERGY_TAKEN =
            Pattern.compile("^-?\\d+ GJ energy (?:neutralized|drained(?: to)?) (.+?) - (.+)$");
    private static final Pattern CLOAK_LOST = Pattern.compile("^Your cloak deactivates due to (.+?)\\.?$");
    private static final String TAKEN_FROM_YOU = "<color=0xffe57f7f>";

    private AggroLineParser() {
    }

    static Optional<Attack> attack(String line) {
        String raw = body(line, "combat");
        if (raw == null) {
            return Optional.empty();
        }
        String text = plain(raw);
        for (Pattern pattern : new Pattern[]{DAMAGE_FROM, MISSES_YOU, WARP_ATTEMPT, JAMMED}) {
            Matcher matcher = pattern.matcher(text);
            if (matcher.matches()) {
                String name = unescape(matcher.group(1));
                return Optional.of(new Attack(name, isPlayer(name)));
            }
        }
        Matcher energy = ENERGY_TAKEN.matcher(text);
        if (!energy.matches()) {
            return Optional.empty();
        }
        String who = unescape(energy.group(1));
        if (who.equals(unescape(energy.group(2)))) {
            return Optional.of(new Attack(who, false));
        }
        return raw.regionMatches(true, 0, TAKEN_FROM_YOU, 0, TAKEN_FROM_YOU.length())
                ? Optional.of(new Attack(who, true))
                : Optional.empty();
    }

    static Optional<String> decloakCause(String line) {
        String raw = body(line, "notify");
        if (raw == null) {
            return Optional.empty();
        }
        Matcher matcher = CLOAK_LOST.matcher(plain(raw));
        return matcher.matches() ? Optional.of(unescape(matcher.group(1))) : Optional.empty();
    }

    private static boolean isPlayer(String name) {
        return name.contains("[") || name.contains("<") || name.endsWith(")");
    }

    private static String body(String line, String kind) {
        Matcher logLine = LOG_LINE.matcher(line.strip());
        return logLine.matches() && kind.equalsIgnoreCase(logLine.group(2)) ? logLine.group(3) : null;
    }

    private static String plain(String raw) {
        return TAG.matcher(raw).replaceAll("").replaceAll("\\s+", " ").strip();
    }

    private static String unescape(String text) {
        return text.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").strip();
    }
}
