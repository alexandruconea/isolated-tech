package com.evefarm.service;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.TradeHub;
import com.evefarm.service.MarketComparison.Cell;
import com.evefarm.service.MarketComparison.Haul;
import com.evefarm.service.MarketComparison.Row;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.PriceListService.Item;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.evefarm.service.MarketPriceServiceTest.quote;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MarketComparisonTest {

    private static final Item PYERITE = new Item(35, "Pyerite", 0.01);

    private static Prices market(TradeHub hub, Double sell, Double buy, int orders) {
        Map<Integer, MarketQuote> quotes = sell == null && buy == null ? Map.of()
                : Map.of(35, quote(35, sell, buy, 1_000, 1_000, orders));
        return new Prices(MarketPlace.of(hub), quotes, Map.of(), Instant.EPOCH, false, 0);
    }

    private static Row row(double salesTax, Prices... markets) {
        return MarketComparison.rows(List.of(PYERITE), List.of(markets), 0, MarketPrice.SELL_MIN, salesTax).getFirst();
    }

    @Test
    void everyMarketIsComparedToTheChosenOne() {
        Row row = row(0, market(TradeHub.JITA, 20.0, 16.0, 9), market(TradeHub.AMARR, 25.0, 20.0, 1),
                market(TradeHub.DODIXIE, null, null, 0));

        assertEquals(new Cell(20.0, null, 0.25, null), row.cells().getFirst());
        assertEquals(new Cell(25.0, 0.25, 0.25, "There is only 1 sell order"), row.cells().get(1));
        assertEquals(new Cell(null, null, null, null), row.cells().get(2));
    }

    @Test
    void aMarketThatOnlyBuysHasNoSpread() {
        Cell cell = row(0, market(TradeHub.JITA, null, 16.0, 9), market(TradeHub.AMARR, 25.0, 20.0, 9)).cells()
                .getFirst();
        assertNull(cell.price());
        assertNull(cell.spread());
        assertNull(row(0, market(TradeHub.JITA, null, 16.0, 9), market(TradeHub.AMARR, 25.0, 20.0, 9)).cells().get(1)
                .difference(), "there is nothing to compare to");
    }

    @Test
    void theBestHaulBuysWhereItIsCheapAndSellsWhereItIsPaidMost() {
        Row row = row(0.1, market(TradeHub.JITA, 20.0, 16.0, 9), market(TradeHub.AMARR, 40.0, 30.0, 9),
                market(TradeHub.DODIXIE, 22.0, 35.0, 9));

        assertEquals(new Haul(0, 2, 20.0, 35.0 * 0.9), row.haul());
        assertEquals(11.5, row.haul().gain(), 1e-9);
        assertEquals(0.575, row.haul().share(), 1e-9);
        assertEquals(1_150, row.haulPerCubicMetre(), 1e-6);
    }

    @Test
    void aHaulThatTheTaxEatsUpIsNotShown() {
        Row row = row(0.05, market(TradeHub.JITA, 20.0, 16.0, 9), market(TradeHub.AMARR, 25.0, 21.0, 9));
        assertNull(row.haul());
        assertNull(row.haulPerCubicMetre());
        assertNull(MarketComparison.bestHaul(35, List.of(), 0));
    }
}
