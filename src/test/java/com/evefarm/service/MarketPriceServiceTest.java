package com.evefarm.service;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.PriceDay;
import com.evefarm.model.PriceMode;
import com.evefarm.model.TradeHub;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.MarketPriceService.Traded;
import com.evefarm.service.PriceHistoryService.Histories;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MarketPriceServiceTest {

    private static final Instant NOON = Instant.parse("2026-12-25T12:00:00Z");
    private static final LocalDate FROM = LocalDate.of(2026, 11, 25);

    static MarketQuote quote(int typeId, Double sell, Double buy, double sellVolume, double buyVolume, int orders) {
        return new MarketQuote(typeId, sell, sell, sell, sell, buy, buy, buy, buy, sellVolume, buyVolume, orders,
                orders, NOON);
    }

    private static List<PriceDay> days(int count, double price, long volume) {
        List<PriceDay> days = new ArrayList<>();
        for (int i = count; i > 0; i--) {
            days.add(new PriceDay(LocalDate.of(2026, 12, 25).minusDays(i), price, price, price, volume, 5));
        }
        return days;
    }

    @Test
    void whatWasTradedIsAveragedByTheAmountSold() {
        List<PriceDay> days = days(7, 10, 0);
        days.set(6, new PriceDay(LocalDate.of(2026, 12, 24), 12, 12, 12, 300, 5));
        days.set(5, new PriceDay(LocalDate.of(2026, 12, 23), 8, 8, 8, 100, 5));

        assertEquals(new Traded(11.0, 400 / 30.0, null), MarketPriceService.traded(days));
        assertEquals(new Traded(null, 0, null), MarketPriceService.traded(List.of()));
        assertEquals(10, MarketPriceService.traded(days(30, 10, 0)).price());
    }

    @Test
    void theChangeIsSinceAWeekBefore() {
        List<PriceDay> days = days(10, 10, 5);
        days.set(9, new PriceDay(LocalDate.of(2026, 12, 24), 12, 12, 12, 5, 5));
        Prices prices = new Prices(MarketPlace.JITA, Map.of(), Map.of(34, MarketPriceService.traded(days)), NOON,
                false, 0);
        assertEquals(0.2, prices.change(34), 1e-9);
        assertNull(prices.change(35));
        assertNull(prices.change(null));
    }

    @Test
    void savedTradesAreShownFirstAndTheRestIsReadLater() {
        MarketQuoteService quotes = mock(MarketQuoteService.class);
        PriceHistoryService histories = mock(PriceHistoryService.class);
        Map<Integer, MarketQuote> byType = Map.of(34, quote(34, 4.0, 3.0, 100, 50, 9));
        when(quotes.quotes(any(), any(), any())).thenReturn(new MarketQuoteService.Quotes(byType, NOON, false));
        when(histories.saved(anyLong(), any(), eq(FROM)))
                .thenReturn(new Histories(List.of(34), Map.of(), Set.of(34)));
        when(histories.read(anyLong(), any(), eq(FROM), any()))
                .thenReturn(new Histories(List.of(34), Map.of(34, days(10, 3.5, 60)), Set.of()));
        MarketPriceService service = new MarketPriceService(quotes, histories, Clock.fixed(NOON, ZoneOffset.UTC));

        Prices prices = service.prices(MarketPlace.JITA, List.of(34), Duration.ZERO);
        assertEquals(1, prices.untraded());
        assertNull(prices.price(34, MarketPrice.TRADED), "not known yet");
        assertNull(prices.soldPerDay(34));
        assertEquals(4.0, prices.price(34, MarketPrice.SELL_MIN));

        Prices complete = service.withTrades(prices, (done, total) -> {
        });
        assertEquals(0, complete.untraded());
        assertEquals(3.5, complete.price(34, MarketPrice.TRADED));
        assertEquals(20.0, complete.soldPerDay(34));
        assertEquals(NOON, complete.readAt());
        assertNull(complete.price(null, MarketPrice.SELL_MIN));
        assertNull(complete.soldPerDay(null));
    }

    @Test
    void severalMarketsAreReadInTheOrderAskedFor() {
        List<MarketPlace> places = List.of(MarketPlace.of(TradeHub.AMARR), MarketPlace.JITA,
                MarketPlaces.regionOf(MarketPlace.JITA), MarketPlace.of(TradeHub.HEK));
        MarketQuoteService quotes = mock(MarketQuoteService.class);
        PriceHistoryService histories = mock(PriceHistoryService.class);
        when(quotes.quotes(any(), any(), any())).thenAnswer(call -> new MarketQuoteService.Quotes(Map.of(34,
                quote(34, (double) places.indexOf(call.<MarketPlace>getArgument(0)), 1.0, 10, 10, 5)), NOON, false));
        when(histories.saved(anyLong(), any(), any())).thenReturn(new Histories(List.of(34), Map.of(), Set.of()));

        List<Prices> prices = new MarketPriceService(quotes, histories, Clock.fixed(NOON, ZoneOffset.UTC))
                .prices(places, List.of(34), Duration.ZERO);

        assertEquals(places, prices.stream().map(Prices::place).toList());
        assertEquals(List.of(0.0, 1.0, 2.0, 3.0),
                prices.stream().map(market -> market.price(34, MarketPrice.SELL_MIN)).toList());
        assertEquals("The Forge (region)", places.get(2).toString());
        assertEquals("Hek", places.get(3).toString());
    }

    @Test
    void aPriceNobodyPaysIsDoubted() {
        Map<Integer, MarketQuote> quotes = Map.of(
                1, quote(1, 10.0, 6.0, 1_000, 500, 9),
                2, quote(2, 30.0, 6.0, 1_000, 500, 9),
                3, quote(3, 10.0, 6.0, 1_000, 500, 1),
                4, quote(4, 10.0, 6.0, 1_000, 500, 9),
                5, quote(5, 10.0, 6.0, 1_000, 500, 2));
        Map<Integer, Traded> traded = Map.of(1, new Traded(9.0, 50, null), 2, new Traded(10.0, 50, null),
                4, new Traded(null, 0, null));
        Prices prices = new Prices(MarketPlace.JITA, quotes, traded, NOON, false, 0);

        assertNull(prices.doubt(1, MarketPrice.SELL_MIN, 100));
        assertEquals("It asks 3.0 times what it really sells for, 10.00 ISK",
                prices.doubt(2, MarketPrice.SELL_MIN, 100));
        assertNull(prices.doubt(2, MarketPrice.TRADED, 100));
        assertEquals("There is only 1 sell order", prices.doubt(3, MarketPrice.SELL_MIN, 100));
        assertEquals("There are only 2 sell orders", prices.doubt(5, MarketPrice.SELL_MIN, 100));
        assertEquals("Nobody bought it in the last 30 days", prices.doubt(4, MarketPrice.SELL_MIN, 100));
        assertNull(prices.doubt(4, MarketPrice.TRADED, 100), "there is no price at all");
        assertNull(prices.doubt(1, MarketPrice.TRADED, 1_500));
        assertEquals("Only 1,500 were bought in the last 30 days", prices.doubt(1, MarketPrice.TRADED, 1_501));
        assertNull(prices.doubt(1, MarketPrice.BUY_MAX, 500));
        assertEquals("The buy orders take only 500", prices.doubt(1, MarketPrice.BUY_MAX, 501));
        assertNull(prices.doubt(99, MarketPrice.SELL_MIN, 1));
    }

    @Test
    void everyPriceTheMarketGivesCanBeChosen() {
        assertEquals("Traded Average", MarketPrice.TRADED.toString());
        assertEquals("Sell Minimum", MarketPrice.SELL_MIN.toString());
        assertEquals(EnumSet.complementOf(EnumSet.of(PriceMode.SELL_MAX, PriceMode.BUY_MIN)),
                Arrays.stream(MarketPrice.values()).map(MarketPrice::mode).filter(Objects::nonNull)
                        .collect(Collectors.toSet()));
    }
}
