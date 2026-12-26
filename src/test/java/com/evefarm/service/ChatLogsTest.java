package com.evefarm.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChatLogsTest {

    @Test
    void theFileNameTellsTheChannelAndTheCharacter() {
        assertEquals(Optional.of(new ChatLogs.Name("Sansha Incursion_FW", "20261225_180000", 95_000_001L)),
                ChatLogs.name(Path.of("Sansha Incursion_FW_20261225_180000_95000001.txt")));
        assertEquals(Optional.empty(), ChatLogs.name(Path.of("20261225_180000_95000001.txt")));
    }

    @Test
    void aMessageHasItsTimeInEveTimeAndItsSender() {
        assertEquals(Optional.of(new ChatLogs.Message(Instant.parse("2026-12-25T18:04:05Z"), "Some Scout",
                        "1DQ1-A  Sabre +2 > gate")),
                ChatLogs.message("\uFEFF[ 2026.12.25 18:04:05 ] Some Scout > 1DQ1-A  Sabre +2 > gate\r"));
        assertEquals(Optional.empty(), ChatLogs.message("          Channel Name:    Local"));
        assertEquals(Optional.empty(), ChatLogs.message("[ 2026.13.45 18:04:05 ] Some Scout > Jita"));
    }

    @Test
    void theChannelsAreTheOnesWithALogExceptLocal(@TempDir Path logs) throws IOException {
        for (String file : List.of("Local_20261225_180000_1.txt", "Alliance_20261224_180000_1.txt",
                "Alliance_20261225_180000_2.txt", "delve.imperium_20261225_180000_1.txt", "notes.txt")) {
            Files.writeString(logs.resolve(file), "");
        }

        assertEquals(List.of("Alliance", "delve.imperium"), List.copyOf(ChatLogs.channels(logs)));
        assertEquals(List.of(), List.copyOf(ChatLogs.channels(logs.resolve("missing"))));
    }

    @Test
    void theChatLogsSitNextToTheGameLogs() {
        assertEquals(Path.of("EVE", "logs", "Chatlogs"), ChatLogs.folder(Path.of("EVE", "logs", "Gamelogs")));
    }
}
