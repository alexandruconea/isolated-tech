package com.evefarm.service;

import com.evefarm.util.AppPaths;
import com.evefarm.util.Platform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class EveLauncherLogs {

    private static final Pattern LAUNCHER_START = Pattern.compile(
            "(?s)\\[client-queue] (?:Queued client startup|Started client from group startup)\\s+\\{"
                    + "[^}]*?\\bproduct:\\s*'eve-online',[^}]*?\\buserId:\\s*(\\d+),"
                    + "[^}]*?\\bcharacterId:\\s*(\\d+),");
    private static final Pattern LAUNCHER_CHARACTER_DETAILS = Pattern.compile(
            "(?s)\\[esi] Fetching details for \\d+ character\\(s\\)\\s+\\{\\s*characterIds:\\s*"
                    + "\\[([^]]+)]\\s*}.{0,50000}?\\[esi] Fetched \\d+ character details?\\s+"
                    + "\\{\\s*userId:\\s*(\\d+)\\s*}");

    private final Supplier<List<Path>> directories;

    EveLauncherLogs(Supplier<List<Path>> directories) {
        this.directories = directories;
    }

    static List<Path> usualDirectories() {
        String home = System.getProperty("user.home", "");
        if (home.isBlank()) {
            return List.of();
        }
        if (Platform.current() == Platform.MAC) {
            return List.of(Path.of(home).resolve("Library/Logs/EVE Online"));
        }
        return AppPaths.eveUserDirectories().stream()
                .map(userDirectory -> userDirectory.resolve("AppData/Roaming/EVE Online/logs"))
                .toList();
    }

    Map<Long, List<Long>> accountCharacters() {
        List<Path> logs = new ArrayList<>();
        for (Path directory : new LinkedHashSet<>(directories.get())) {
            if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            try (Stream<Path> files = Files.list(directory)) {
                files.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                        .filter(path -> !Files.isSymbolicLink(path))
                        .filter(path -> path.getFileName().toString().matches("eve-online-launcher-[\\d.-]+\\.log"))
                        .forEach(logs::add);
            } catch (IOException | SecurityException ignored) {
            }
        }
        logs.sort(Comparator.comparingLong(EveLauncherLogs::lastModified));
        Map<Long, Long> characterAccounts = new LinkedHashMap<>();
        int first = Math.max(0, logs.size() - 200);
        for (Path log : logs.subList(first, logs.size())) {
            try {
                if (Files.size(log) <= 10_000_000) {
                    readAccountAssociations(Files.readString(log), characterAccounts);
                }
            } catch (IOException | SecurityException ignored) {
            }
        }
        Map<Long, LinkedHashSet<Long>> grouped = new LinkedHashMap<>();
        characterAccounts.forEach((characterId, accountId) ->
                grouped.computeIfAbsent(accountId, ignored -> new LinkedHashSet<>()).add(characterId));
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        grouped.forEach((accountId, characterIds) -> result.put(accountId, List.copyOf(characterIds)));
        return Map.copyOf(result);
    }

    private static void readAccountAssociations(String log, Map<Long, Long> characterAccounts) {
        Matcher startup = LAUNCHER_START.matcher(log);
        while (startup.find()) {
            long accountId = Long.parseLong(startup.group(1));
            long characterId = Long.parseLong(startup.group(2));
            characterAccounts.put(characterId, accountId);
        }
        Matcher details = LAUNCHER_CHARACTER_DETAILS.matcher(log);
        while (details.find()) {
            long accountId = Long.parseLong(details.group(2));
            Matcher ids = Pattern.compile("\\d+").matcher(details.group(1));
            while (ids.find()) {
                characterAccounts.put(Long.parseLong(ids.group()), accountId);
            }
        }
    }

    private static long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }
}
