package com.evefarm.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LogTailTest {

    @TempDir
    Path folder;

    @Test
    void aLineThatNeverEndsIsNotKeptAndTheNextOnesAreStillRead() throws IOException {
        byte[] endless = "x".repeat(50_000).getBytes(StandardCharsets.UTF_16LE);
        byte[] rest = "rest\nnext\n".getBytes(StandardCharsets.UTF_16LE);
        Path file = folder.resolve("chat.txt");
        Files.write(file, endless);
        Files.write(file, Arrays.copyOfRange(rest, 0, 1), StandardOpenOption.APPEND);
        LogTail tail = new LogTail(file, StandardCharsets.UTF_16LE, 0);

        assertEquals(List.of(), tail.readNewLines());
        Files.write(file, Arrays.copyOfRange(rest, 1, rest.length), StandardOpenOption.APPEND);

        assertEquals(List.of("rest", "next"), tail.readNewLines());
    }
}
