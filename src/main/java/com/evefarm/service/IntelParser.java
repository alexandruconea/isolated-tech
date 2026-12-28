package com.evefarm.service;

import com.evefarm.model.StarMap;
import com.evefarm.model.StarSystem;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class IntelParser {

    record Mention(List<StarSystem> systems, List<String> ships, int plus, boolean clear, boolean question) {
    }

    private static final Pattern EDGES = Pattern.compile("^[\\p{Punct}&&[^+\\-]]+|[\\p{Punct}&&[^+\\-]]+$");
    private static final Pattern PLUS = Pattern.compile("^(?:\\+(\\d{1,3})|(\\d{1,3})\\+)$");
    private static final Pattern NUMBER = Pattern.compile("^\\d{1,3}$");
    private static final int LONGEST_NAME = 4;
    private static final int SHORTEST_ABBREVIATION = 3;
    private static final Set<String> CLEAR = Set.of("clr", "clear", "cleared");
    private static final Set<String> NEGATIONS = Set.of("not", "no", "isnt", "isn't", "aint", "ain't");
    private static final Set<String> STATUS = Set.of("status", "stat");
    private static final Set<String> GATE = Set.of("gate", "gates");

    private final StarMap map;
    private final Map<String, String> ships;

    IntelParser(StarMap map, Map<String, String> shipsByLowerCaseName) {
        this.map = map;
        this.ships = shipsByLowerCaseName;
    }

    Mention parse(String text) {
        String[] words = text.strip().split("\\s+");
        for (int i = 0; i < words.length; i++) {
            words[i] = EDGES.matcher(words[i]).replaceAll("");
        }
        boolean[] used = new boolean[words.length];
        Map<Long, StarSystem> places = new LinkedHashMap<>();
        Map<Long, StarSystem> gates = new LinkedHashMap<>();
        Set<String> named = new LinkedHashSet<>();
        for (int size = LONGEST_NAME; size >= 1; size--) {
            for (int start = 0; start + size <= words.length; start++) {
                if (isUsed(used, start, size)) {
                    continue;
                }
                String phrase = String.join(" ", List.of(words).subList(start, start + size));
                Optional<StarSystem> system = system(phrase, size);
                String ship = ships.get(phrase.toLowerCase(Locale.ROOT));
                if (system.isEmpty() && ship == null) {
                    continue;
                }
                Map<Long, StarSystem> kind = isGate(words, start, size) ? gates : places;
                system.ifPresentOrElse(found -> kind.put(found.id(), found), () -> named.add(ship));
                for (int i = start; i < start + size; i++) {
                    used[i] = true;
                }
            }
        }
        Map<Long, StarSystem> systems = places.isEmpty() ? gates : places;
        return mention(text, words, used, new ArrayList<>(systems.values()), new ArrayList<>(named));
    }

    private static boolean isGate(String[] words, int start, int size) {
        int after = start + size;
        boolean namesTheGate = after < words.length && GATE.contains(words[after].toLowerCase(Locale.ROOT));
        boolean leadsThere = start >= 2 && words[start - 1].equalsIgnoreCase("to")
                && GATE.contains(words[start - 2].toLowerCase(Locale.ROOT));
        return namesTheGate || leadsThere;
    }

    private static Mention mention(String text, String[] words, boolean[] used, List<StarSystem> systems,
                                   List<String> ships) {
        int plus = 0;
        boolean clear = false;
        for (int i = 0; i < words.length; i++) {
            if (used[i]) {
                continue;
            }
            String word = words[i].toLowerCase(Locale.ROOT);
            String next = i + 1 < words.length ? words[i + 1] : "";
            Matcher more = PLUS.matcher(word);
            if (more.matches()) {
                plus += Integer.parseInt(more.group(1) != null ? more.group(1) : more.group(2));
            } else if (word.equals("+") && NUMBER.matcher(next).matches()) {
                plus += Integer.parseInt(next);
            } else if (CLEAR.contains(word)) {
                clear |= !negated(words, i);
            }
        }
        boolean question = text.strip().endsWith("?") || STATUS.contains(words[0].toLowerCase(Locale.ROOT));
        return new Mention(List.copyOf(systems), List.copyOf(ships), plus, clear, question);
    }

    private static boolean negated(String[] words, int at) {
        int before = at - 1;
        if (before >= 0 && words[before].equalsIgnoreCase("yet")) {
            before--;
        }
        return before >= 0 && NEGATIONS.contains(words[before].toLowerCase(Locale.ROOT));
    }

    private Optional<StarSystem> system(String phrase, int size) {
        boolean coded = phrase.indexOf('-') >= 0 || phrase.chars().anyMatch(Character::isDigit);
        Optional<StarSystem> exact = map.find(phrase);
        if (exact.isPresent()) {
            return coded || Character.isUpperCase(phrase.charAt(0)) ? exact : Optional.empty();
        }
        boolean abbreviation = size == 1 && coded && phrase.length() >= SHORTEST_ABBREVIATION
                && phrase.chars().anyMatch(c -> Character.isLetter(c) || c == '-') && !phrase.startsWith("+");
        if (!abbreviation) {
            return Optional.empty();
        }
        List<StarSystem> starting = map.systems().stream()
                .filter(system -> system.name().regionMatches(true, 0, phrase, 0, phrase.length()))
                .limit(2)
                .toList();
        return starting.size() == 1 ? Optional.of(starting.getFirst()) : Optional.empty();
    }

    private static boolean isUsed(boolean[] used, int start, int size) {
        for (int i = start; i < start + size; i++) {
            if (used[i]) {
                return true;
            }
        }
        return false;
    }
}
