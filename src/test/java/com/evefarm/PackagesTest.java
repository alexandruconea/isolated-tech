package com.evefarm;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackagesTest {

    private static final Pattern CLASS_OF_THE_APP = Pattern.compile("com/evefarm/((?:[a-z]\\w*/)*)([A-Z]\\w*)");

    @Test
    void noPackagesNeedEachOtherInACircle() throws Exception {
        Map<String, Map<String, String>> uses = uses();

        Map<String, Map<String, String>> circles = new TreeMap<>();
        uses.forEach((from, used) -> used.forEach((to, example) -> {
            if (reachable(uses, to).contains(from)) {
                circles.computeIfAbsent(from, ignored -> new TreeMap<>()).put(to, example);
            }
        }));
        assertEquals(Map.of(), circles);
        assertTrue(reachable(uses, "").contains("ui/base/"), "the start of the app reaches every part of it");
    }

    private static Map<String, Map<String, String>> uses() throws Exception {
        Path root = Path.of(Main.class.getResource("Main.class").toURI()).getParent();
        Map<String, Map<String, String>> uses = new TreeMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            List<Path> classes = files.filter(file -> file.toString().endsWith(".class")).toList();
            assertTrue(classes.size() > 1_000, () -> "only " + classes.size() + " classes found");
            for (Path file : classes) {
                addUses(uses, root.relativize(file).toString().replace('\\', '/'), file);
            }
        }
        return uses;
    }

    private static void addUses(Map<String, Map<String, String>> uses, String name, Path file) throws IOException {
        String from = name.substring(0, name.lastIndexOf('/') + 1);
        String names = Files.readString(file, StandardCharsets.ISO_8859_1);
        CLASS_OF_THE_APP.matcher(names).results().filter(used -> !used.group(1).equals(from))
                .forEach(used -> uses.computeIfAbsent(from, ignored -> new TreeMap<>())
                        .putIfAbsent(used.group(1), name + " uses " + used.group(2)));
    }

    private static Set<String> reachable(Map<String, Map<String, String>> uses, String start) {
        Set<String> reached = new TreeSet<>();
        Deque<String> next = new ArrayDeque<>(List.of(start));
        while (!next.isEmpty()) {
            for (String used : uses.getOrDefault(next.pop(), Map.of()).keySet()) {
                if (reached.add(used)) {
                    next.push(used);
                }
            }
        }
        return reached;
    }
}
