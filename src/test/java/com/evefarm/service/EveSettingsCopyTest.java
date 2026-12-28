package com.evefarm.service;

import com.evefarm.service.EveSettingsService.CopyRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EveSettingsCopyTest {

    @TempDir
    Path directory;

    private Path root;
    private Path profile;

    @BeforeEach
    void setUp() throws IOException {
        root = directory.resolve("c_ccp_eve_tq_tranquility");
        profile = Files.createDirectories(root.resolve("settings_Default"));
        Files.writeString(profile.resolve("core_char_1.dat"), "source character");
        Files.writeString(profile.resolve("core_user_10.dat"), "source account");
        Files.writeString(profile.resolve("core_user_20.dat"), "old account");
    }

    private IOException copyWhileTheAccountIsLocked() {
        CopyRequest both = new CopyRequest(root, profile.resolve("core_char_1.dat"),
                profile.resolve("core_char_2.dat"), profile.resolve("core_user_10.dat"),
                profile.resolve("core_user_20.dat"));
        return assertThrows(IOException.class, () -> EveSettingsCopy.copy(both, (from, to) -> {
            if (to.endsWith("core_user_20.dat")) {
                throw new IOException("the file is locked");
            }
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }));
    }

    private List<String> files() throws IOException {
        try (Stream<Path> files = Files.list(profile)) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void aCopyThatFailsHalfwayPutsBackWhatWasThere() throws IOException {
        Files.writeString(profile.resolve("core_char_2.dat"), "old character");

        IOException failure = copyWhileTheAccountIsLocked();

        assertEquals("the file is locked", failure.getMessage());
        assertEquals(0, failure.getSuppressed().length);
        assertEquals("old character", Files.readString(profile.resolve("core_char_2.dat")));
        assertEquals("old account", Files.readString(profile.resolve("core_user_20.dat")));
    }

    @Test
    void aCopyThatFailsLeavesNoNewFileBehind() throws IOException {
        copyWhileTheAccountIsLocked();

        assertEquals(List.of("core_char_1.dat", "core_user_10.dat", "core_user_20.dat"), files());
    }
}
