package com.evefarm.pictures;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

final class EveFolder {

    private static final long[] ACCOUNTS = {30_089_031, 32_231_123, 41_000_777};
    private static final int CHARACTERS_OF_AN_ACCOUNT = 3;
    private static final Map<String, Integer> CHARACTERS_IN = Map.of("settings_Default", 5, "settings_Mining", 3);

    static Path write(Path home, List<Long> characters) throws IOException {
        Path folder = home.resolve("eve/c_eve_sharedcache_tq_tranquility");
        FileTime lastWeek = FileTime.from(Instant.now().minus(Duration.ofDays(8)));
        for (Map.Entry<String, Integer> profile : CHARACTERS_IN.entrySet()) {
            Path settings = Files.createDirectories(folder.resolve(profile.getKey()));
            for (long character : characters.subList(0, profile.getValue())) {
                write(settings.resolve("core_char_" + character + ".dat"), "layout " + character, lastWeek);
            }
            for (long account : ACCOUNTS) {
                write(settings.resolve("core_user_" + account + ".dat"), "keys " + account, lastWeek);
            }
        }
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < characters.size(); i++) {
            log.append("""
                    [client-queue] Queued client startup {
                      product: 'eve-online',
                      userId: %d,
                      characterId: %d,
                    }
                    """.formatted(ACCOUNTS[i / CHARACTERS_OF_AN_ACCOUNT], characters.get(i)));
        }
        Path logs = Files.createDirectories(home.resolve("AppData/Roaming/EVE Online/logs"));
        write(logs.resolve("eve-online-launcher-2026.12.20.log"), log.toString(), lastWeek);
        return folder;
    }

    private static void write(Path file, String text, FileTime written) throws IOException {
        Files.writeString(file, text);
        Files.setLastModifiedTime(file, written);
    }

    private EveFolder() {
    }
}
