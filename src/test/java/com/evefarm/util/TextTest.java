package com.evefarm.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextTest {

    @Test
    void htmlSpecialCharactersAreEscaped() {
        assertEquals("Zainou 'Snapshot' &lt;b&gt; &amp; &quot;x&quot;",
                Text.escapeHtml("Zainou 'Snapshot' <b> & \"x\""));
    }

    @Test
    void countsAreGroupedInThousands() {
        assertEquals("1,234,567", Text.count(1_234_567));
        assertEquals("0", Text.count(0));
        assertEquals("-1,500", Text.count(-1_500));
    }

    @Test
    void namesAreListedLikeInASentence() {
        assertEquals("", Text.listed(List.of()));
        assertEquals("Gas", Text.listed(List.of("Gas")));
        assertEquals("Gas and Ice", Text.listed(List.of("Gas", "Ice")));
        assertEquals("Gas, Ice and Storm", Text.listed(List.of("Gas", "Ice", "Storm")));
    }

    @Test
    void identifiersFromEveBecomeTitleCaseWords() {
        assertEquals("Item Exchange", Text.titleCase("item_exchange"));
        assertEquals("Bounty Prizes", Text.titleCase("bounty_prizes"));
        assertEquals("Hangar All", Text.titleCase("HangarAll"));
        assertEquals("Hi Slot0", Text.titleCase("HiSlot0"));
        assertEquals("", Text.titleCase(null));
        assertEquals("", Text.titleCase("  "));
    }

    @Test
    void oneThingIsNotCalledMany() {
        assertEquals("1 change", Text.count(1, "change"));
        assertEquals("0 changes", Text.count(0, "change"));
        assertEquals("2 other NPCs", Text.count(2, "other NPC"));
        assertEquals("1,204 ships", Text.count(1_204, "ship"));
        assertEquals("2 entries", Text.count(2, "entry"));
        assertEquals("3 days", Text.count(3, "day"));
        assertEquals("12 gases", Text.count(12, "gas"));
        assertEquals("1 kind of ice", Text.count(1, "kind of ice"));
        assertEquals("8 kinds of ice", Text.count(8, "kind of ice"));
    }
}
