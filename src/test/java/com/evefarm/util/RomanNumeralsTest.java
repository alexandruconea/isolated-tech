package com.evefarm.util;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RomanNumeralsTest {

    @Test
    void aNumberIsWrittenAsEveNamesItsPlanets() {
        assertEquals("IV", RomanNumerals.of(4));
        assertEquals("XIX", RomanNumerals.of(19));
        assertEquals("XXVIII", RomanNumerals.of(28));
        assertEquals("0", RomanNumerals.of(0));
    }

    @Test
    void aRomanNumeralIsReadBack() {
        assertEquals(OptionalInt.of(14), RomanNumerals.parse("XIV"));
        assertEquals(OptionalInt.of(9), RomanNumerals.parse("ix"));
        assertEquals(OptionalInt.empty(), RomanNumerals.parse("Tama"));
        assertEquals(OptionalInt.empty(), RomanNumerals.parse(""));
    }
}
