package com.evefarm.service;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StraightLinesTest {

    private static Map<String, List<String>> linked(String... pairs) {
        Map<String, List<String>> linked = new HashMap<>();
        for (String pair : pairs) {
            String from = pair.substring(0, 1);
            String to = pair.substring(1);
            linked.computeIfAbsent(from, ignored -> new ArrayList<>()).add(to);
            linked.computeIfAbsent(to, ignored -> new ArrayList<>()).add(from);
        }
        return linked;
    }

    @Test
    void whatIsLinkedEndsUpAtTheSameHeight() {
        List<List<String>> ordered = StraightLines.order(List.of(List.of("a", "b", "c"), List.of("1", "2", "3")),
                linked("a3", "b1", "c2"));

        Map<String, String> pairs = Map.of("a", "3", "b", "1", "c", "2");
        assertEquals(ordered.get(0).stream().map(pairs::get).toList(), ordered.get(1));
    }

    @Test
    void aLinkCanSkipAColumn() {
        List<List<String>> ordered = StraightLines.order(
                List.of(List.of("a", "b"), List.of("k", "l"), List.of("x", "y")),
                linked("ay", "bx", "ak", "bl"));

        assertEquals(ordered.get(0).indexOf("a"), ordered.get(2).indexOf("y"));
        assertEquals(ordered.get(0).indexOf("a"), ordered.get(1).indexOf("k"));
    }

    @Test
    void whatHasNoLinksIsKeptToo() {
        List<List<String>> ordered = StraightLines.order(List.of(List.of("a", "b", "c"), List.of("1")), linked("c1"));

        assertEquals(Set.of("a", "b", "c"), Set.copyOf(ordered.getFirst()));
        assertEquals("c", ordered.getFirst().get(1), "the only one that is linked stands across from its link");
        assertEquals(List.of("1"), ordered.getLast());
    }
}
