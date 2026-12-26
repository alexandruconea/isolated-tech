package com.evefarm.esi;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StaticDataTest {

    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");

    private final StaticFiles files = StaticFiles.of(Map.of(StaticData.TYPES, "types", StaticData.GROUPS, "groups"));
    private final Clock clock = mock(Clock.class);
    private final StaticData data = files.open(clock);

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW);
    }

    @Test
    void everyFileComesUnderItsName() {
        assertEquals(Map.of(StaticData.TYPES, "types", StaticData.GROUPS, "groups"),
                data.files(StaticData.TYPES, StaticData.GROUPS));
    }

    @Test
    void aFileNeededByTwoListsIsDownloadedOnce() {
        CompletableFuture<Map<String, String>> other =
                CompletableFuture.supplyAsync(() -> data.files(StaticData.TYPES, StaticData.GROUPS));
        data.files(StaticData.TYPES);
        other.join();

        files.wasAskedFor(StaticData.TYPES, 1);
        files.wasAskedFor(StaticData.GROUPS, 1);
    }

    @Test
    void aFileIsNotKeptForLong() {
        data.files(StaticData.TYPES);
        when(clock.instant()).thenReturn(NOW.plus(StaticData.KEPT));

        data.files(StaticData.TYPES);

        files.wasAskedFor(StaticData.TYPES, 2);
    }

    @Test
    void aFileThatCouldntBeDownloadedIsAskedForAgain() {
        files.cannotGive(StaticData.TYPES);
        assertThrows(IllegalStateException.class, () -> data.files(StaticData.GROUPS, StaticData.TYPES));

        files.has(StaticData.TYPES, "better types");

        assertEquals("better types", data.files(StaticData.GROUPS, StaticData.TYPES).get(StaticData.TYPES));
        files.wasAskedFor(StaticData.GROUPS, 1);
    }
}
