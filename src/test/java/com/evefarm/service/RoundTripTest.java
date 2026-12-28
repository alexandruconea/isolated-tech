package com.evefarm.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RoundTripTest {

    private static int[][] line(int systems) {
        int[][] jumps = new int[systems][systems];
        for (int from = 0; from < systems; from++) {
            for (int to = 0; to < systems; to++) {
                jumps[from][to] = Math.abs(from - to);
            }
        }
        return jumps;
    }

    @Test
    void aRoundGoesThereAndBack() {
        assertEquals(8, RoundTrip.jumps(line(5), List.of(3, 0, 4, 1)));
    }

    @Test
    void oneSystemOrNoneTakesNoJumps() {
        assertEquals(0, RoundTrip.jumps(line(3), List.of(2)));
        assertEquals(0, RoundTrip.jumps(line(3), List.of()));
    }

    @Test
    void theRoundIsUntangled() {
        int[][] ring = new int[8][8];
        for (int from = 0; from < 8; from++) {
            for (int to = 0; to < 8; to++) {
                int apart = Math.abs(from - to);
                ring[from][to] = Math.min(apart, 8 - apart);
            }
        }

        assertEquals(8, RoundTrip.jumps(ring, List.of(0, 4, 2, 6, 1, 5, 3, 7)));
    }
}
