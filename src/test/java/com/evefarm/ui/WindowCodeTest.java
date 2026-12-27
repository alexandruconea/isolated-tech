package com.evefarm.ui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindowCodeTest {

    private static final Pattern DATABASE_CLASS = Pattern.compile("com/evefarm/db/[\\w/]+");
    private static final Set<String> SAVED_IN_THE_BACKGROUND = Set.of("com/evefarm/db/dao/SettingsDao",
            "com/evefarm/db/dao/TableColumnStateDao");

    @Test
    void theWindowsReachTheDatabaseOnlyThroughServices() throws Exception {
        Path windows = Path.of(MainFrame.class.getResource("MainFrame.class").toURI()).getParent();
        Map<String, Set<String>> found = new TreeMap<>();
        try (Stream<Path> files = Files.walk(windows)) {
            List<Path> classes = files.filter(file -> file.toString().endsWith(".class")).toList();
            assertTrue(classes.size() > 500, () -> "only " + classes.size() + " classes found");
            for (Path file : classes) {
                Set<String> used = databaseClassesIn(file);
                if (!used.isEmpty()) {
                    found.put(windows.relativize(file).toString(), used);
                }
            }
        }

        assertEquals(Map.of(), found);
    }

    private static Set<String> databaseClassesIn(Path file) throws IOException {
        String names = Files.readString(file, StandardCharsets.ISO_8859_1);
        Set<String> used = new TreeSet<>(DATABASE_CLASS.matcher(names).results().map(MatchResult::group).toList());
        used.removeAll(SAVED_IN_THE_BACKGROUND);
        return used;
    }
}
