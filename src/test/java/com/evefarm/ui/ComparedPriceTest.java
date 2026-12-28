package com.evefarm.ui;

import com.evefarm.service.MarketComparison.Cell;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComparedPriceTest {

    private static ComparedPrice in(String market, Double price, Double difference, String doubt) {
        return ComparedPrice.of(new Cell(price, difference, null, doubt), market, "Jita");
    }

    @Test
    void theToolTipSaysHowFarItIsFromTheOther() {
        assertEquals("25.00 ISK in Amarr, 25.0% more than in Jita", in("Amarr", 25.0, 0.25, null).toolTip());
        assertEquals("15.00 ISK in Amarr, 25.0% less than in Jita", in("Amarr", 15.0, -0.25, null).toolTip());
        assertEquals("20.00 ISK in Amarr, the same as in Jita", in("Amarr", 20.0, 0.0, null).toolTip());
        assertEquals("20.00 ISK in Jita", in("Jita", 20.0, null, null).toolTip());
        assertEquals("It has no price in Amarr", in("Amarr", null, null, null).toolTip());
    }

    @Test
    void aPriceThatCantBeTrustedSaysWhy() {
        ComparedPrice doubted = in("Amarr", 90.0, 3.5, "There is only 1 sell order");
        assertEquals("90.00 ISK in Amarr, 350.0% more than in Jita\nThere is only 1 sell order", doubted.toolTip());
        assertFalse(doubted.trusted());
        assertTrue(in("Amarr", 25.0, 0.25, null).trusted());
    }

    @Test
    void onlyTheMarketComparedToIsTheReference() {
        assertTrue(in("Jita", 20.0, null, null).reference());
        assertFalse(in("Amarr", 20.0, null, null).reference());
        assertEquals("20.00", in("Jita", 20.0, null, null).toString());
        assertEquals("", in("Jita", null, null, null).toString());
    }

    @Test
    void sortingPutsTheBiggestDifferenceLastAndDoubtfulPricesFirst() {
        ComparedPrice missing = in("Amarr", null, null, null);
        ComparedPrice doubted = in("Amarr", 90.0, 3.5, "There is only 1 sell order");
        ComparedPrice less = in("Amarr", 15.0, -0.25, null);
        ComparedPrice more = in("Amarr", 25.0, 0.25, null);
        List<ComparedPrice> prices = new ArrayList<>(List.of(more, doubted, less, missing));
        prices.sort(null);
        assertEquals(List.of(missing, doubted, less, more), prices);

        List<ComparedPrice> jita = new ArrayList<>(List.of(in("Jita", 9.0, null, null), in("Jita", 2.0, null, null)));
        jita.sort(null);
        assertEquals("2.00", jita.getFirst().toString(), "the market compared to sorts by its price");
    }
}
