package com.evefarm.esi;

import com.evefarm.model.Wormhole;
import com.evefarm.model.Wormhole.Size;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ScoutApiTest {

    private static String hole(String type, boolean completed, String size) {
        return """
                {"signature_type":"%s","completed":%s,"max_ship_size":"%s","expires_at":"2026-12-25T10:00:00.000Z",
                "out_system_id":31000005,"out_system_name":"Thera","out_signature":"THE-001",
                "in_system_id":30000142,"in_system_name":"Jita","in_signature":"JIT-001"}"""
                .formatted(type, completed, size);
    }

    @Test
    void onlyWormholesWithBothEndsKnownAreRead() {
        List<Wormhole> found = ScoutApi.parse("[" + String.join(",", hole("wormhole", true, "xlarge"),
                hole("wormhole", false, "large"), hole("combat", true, "large"), hole("wormhole", true, "new"))
                + "]");

        assertEquals(List.of(new Wormhole(31_000_005L, "Thera", "THE-001", 30_000_142L, "JIT-001", Size.XLARGE,
                Instant.parse("2026-12-25T10:00:00Z")), new Wormhole(31_000_005L, "Thera", "THE-001", 30_000_142L,
                "JIT-001", Size.UNKNOWN, Instant.parse("2026-12-25T10:00:00Z"))), found);
    }

    @Test
    void aWormholeWithAnUnreadableClosingTimeDoesNotHideTheOthers() {
        String unreadable = hole("wormhole", true, "large").replace("2026-12-25T10:00:00.000Z", "tomorrow");
        try (LogLines log = new LogLines(ScoutApi.class.getName())) {
            List<Wormhole> found = ScoutApi.parse("[" + String.join(",", unreadable, hole("wormhole", true, "xlarge"),
                    unreadable) + "]");

            assertEquals(List.of(Size.XLARGE), found.stream().map(Wormhole::size).toList());
            assertEquals(List.of("WARNING: Left out 2 of 3 signatures from EvE-Scout: "
                    + "the time when the wormhole closes couldn't be read"), log.all());
        }
    }

    @Test
    void anAnswerThatIsNotAListIsAFailure() {
        assertThrows(IllegalStateException.class, () -> ScoutApi.parse("{\"error\":\"closed\"}"));
    }
}
