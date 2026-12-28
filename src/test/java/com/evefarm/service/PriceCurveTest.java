package com.evefarm.service;

import com.evefarm.model.PriceDay;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceCurveTest {

    private static final LocalDate FIRST = LocalDate.of(2026, 11, 1);
    private static final List<PriceDay> STEADY_WITH_A_JOKE = IntStream.range(0, 30)
            .mapToObj(i -> new PriceDay(FIRST.plusDays(i), i == 27 ? 9_000 : 10, 12, 9, 100, 5)).toList();

    @Test
    void outliersStayInSightOnlyWhenAskedFor() {
        PriceCurve everything = PriceCurve.of(STEADY_WITH_A_JOKE, false);
        PriceCurve usual = PriceCurve.of(STEADY_WITH_A_JOKE, true);

        assertEquals(30, everything.days().size());
        assertEquals(29, usual.days().size());
        assertEquals(1_808, everything.shortAverage().getLast().value(), 1e-9);
        assertEquals(10, usual.shortAverage().getLast().value(), 1e-9);
        assertEquals(26, everything.shortAverage().size());
        assertEquals(11, everything.longAverage().size());
    }

    @Test
    void anOutlierNeverMovesTheForecast() {
        PriceCurve everything = PriceCurve.of(STEADY_WITH_A_JOKE, false);

        assertEquals(PriceCurve.of(STEADY_WITH_A_JOKE, true).forecast(), everything.forecast());
        assertEquals(10, everything.forecast().getLast().value(), 1e-9);
        assertEquals(FIRST.plusDays(34), everything.forecast().getLast().day());
    }

    @Test
    void withoutTradesThereIsNothingToDraw() {
        assertTrue(PriceCurve.of(List.of(), true).isEmpty());
        assertEquals(PriceCurve.NONE, PriceCurve.of(List.of(), false));
        assertFalse(PriceCurve.of(STEADY_WITH_A_JOKE, true).isEmpty());
    }
}
