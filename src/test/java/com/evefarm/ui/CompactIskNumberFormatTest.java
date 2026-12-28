package com.evefarm.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CompactIskNumberFormatTest {

    @Test
    void bigAmountsAreShortened() {
        CompactIskNumberFormat format = new CompactIskNumberFormat();
        assertEquals("1.5T", format.format(1_500_000_000_000d));
        assertEquals("2B", format.format(2_000_000_000d));
        assertEquals("-12.3M", format.format(-12_345_678d));
        assertEquals("999", format.format(999L));
        assertEquals("0", format.format(0));
    }

    @Test
    void theLabelsOfAnAxisGetTheDecimalsTheyNeedToDiffer() {
        assertEquals("4.025", new CompactIskNumberFormat(() -> 0.005).format(4.025));
        assertEquals("4.05", new CompactIskNumberFormat(() -> 0.05).format(4.05));
        assertEquals("1.225M", new CompactIskNumberFormat(() -> 5_000).format(1_225_000));
        assertEquals("1.2M", new CompactIskNumberFormat(() -> 100_000).format(1_200_000));
        assertEquals("380B", new CompactIskNumberFormat(() -> 20_000_000_000d).format(380_000_000_000d));
        assertEquals("4.0251", new CompactIskNumberFormat(() -> 1e-9).format(4.02512), "never more than four");
        assertEquals("7.1", new CompactIskNumberFormat(() -> 0).format(7.12));
    }

    @Test
    void theNumberOfDecimalsCanBeChosen() {
        assertEquals("1.23K", new CompactIskNumberFormat(2).format(1_234));
    }
}
