package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.MarketQuoteDao;
import com.evefarm.esi.FuzzworkApi;
import com.evefarm.esi.dto.FuzzworkAggregateDto;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.PriceMode;
import com.evefarm.model.TradeHub;
import com.evefarm.service.MarketQuoteService.Quotes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class MarketQuoteServiceTest {

    private static final Instant NOON = Instant.parse("2026-12-25T12:00:00Z");
    private static final MarketPlace THE_FORGE = MarketPlace.region(10_000_002, "The Forge");

    private final FuzzworkApi fuzzwork = mock(FuzzworkApi.class);
    private MarketQuoteDao dao;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        dao = new MarketQuoteDao(database);
    }

    private MarketQuoteService at(Instant now) {
        return new MarketQuoteService(fuzzwork, dao, Clock.fixed(now, ZoneOffset.UTC));
    }

    private Quotes read(Instant now, MarketPlace place, List<Integer> types) {
        return at(now).quotes(place, types, Duration.ofMinutes(30));
    }

    private static FuzzworkAggregateDto aggregate(String sellMin, String buyMax) {
        return new FuzzworkAggregateDto(
                new FuzzworkAggregateDto.Side("2.5", buyMax, "0.01", "2.6", "500.0", "2.9", "7"),
                new FuzzworkAggregateDto.Side("4.5", "5000.0", sellMin, "3.6", "900.0", "3.2", "32"));
    }

    @Test
    void everyPriceModeReadsItsOwnNumber() {
        MarketQuote quote = MarketQuoteService.quote(34, aggregate("3.0", "2.0"), NOON);

        assertEquals(3.0, quote.price(PriceMode.SELL_MIN));
        assertEquals(3.2, quote.price(PriceMode.SELL_PERCENTILE));
        assertEquals(3.6, quote.price(PriceMode.SELL_MEDIAN));
        assertEquals(4.5, quote.price(PriceMode.SELL_AVG));
        assertEquals(2.5, quote.price(PriceMode.MIDPOINT));
        assertEquals(2.0, quote.price(PriceMode.BUY_MAX));
        assertEquals(2.9, quote.price(PriceMode.BUY_PERCENTILE));
        assertEquals(2.6, quote.price(PriceMode.BUY_MEDIAN));
        assertEquals(2.5, quote.price(PriceMode.BUY_AVG));
        assertEquals(32, quote.orders(PriceMode.SELL_MIN));
        assertEquals(7, quote.orders(PriceMode.BUY_MAX));
        assertEquals(7, quote.orders(PriceMode.MIDPOINT));
        assertEquals(900, quote.sellVolume());
        assertEquals(500, quote.buyVolume());
        assertTrue(Arrays.stream(PriceMode.values()).allMatch(mode -> quote.price(mode) != null));
    }

    @Test
    void nothingForSaleIsNoPriceRatherThanZero() {
        FuzzworkAggregateDto.Side none = new FuzzworkAggregateDto.Side("0", "0", "0", "0", "0", "0", "0");
        MarketQuote quote = MarketQuoteService.quote(34, new FuzzworkAggregateDto(none, none), NOON);
        assertNull(quote.price(PriceMode.SELL_MIN));
        assertNull(quote.price(PriceMode.MIDPOINT));
        assertNull(MarketQuoteService.quote(34, null, NOON).price(PriceMode.BUY_MAX));
        assertNull(MarketQuoteService.quote(34, new FuzzworkAggregateDto(null, null), NOON).price(PriceMode.BUY_MAX));
    }

    @Test
    void pricesAreReadAgainOnlyAfterHalfAnHourAndForEachPlace() {
        when(fuzzwork.fetchAggregates(any(), any())).thenReturn(Map.of(34, aggregate("3.0", "2.0")));

        Quotes first = read(NOON, MarketPlace.JITA, List.of(34, 35));
        assertEquals(3.0, first.byType().get(34).price(PriceMode.SELL_MIN));
        assertNull(first.byType().get(35).price(PriceMode.SELL_MIN), "nobody sells it there");
        assertNull(first.byType().get(36), "not asked for");
        assertEquals(NOON, first.oldest());
        assertFalse(first.outdated());
        verify(fuzzwork).fetchAggregates(MarketPlace.JITA, List.of(34, 35));

        assertEquals(first, read(NOON.plusSeconds(1_700), MarketPlace.JITA, List.of(34, 35)));
        verifyNoMoreInteractions(fuzzwork);

        read(NOON, THE_FORGE, List.of(34));
        verify(fuzzwork).fetchAggregates(THE_FORGE, List.of(34));

        Instant later = NOON.plusSeconds(1_800);
        assertEquals(later, read(later, MarketPlace.JITA, List.of(34)).oldest());
        verify(fuzzwork).fetchAggregates(MarketPlace.JITA, List.of(34));
    }

    @Test
    void theSavedPricesAreShownWhenTheServiceIsDown() {
        when(fuzzwork.fetchAggregates(any(), any())).thenReturn(Map.of(34, aggregate("3.0", "2.0")));
        read(NOON, MarketPlace.JITA, List.of(34));
        clearInvocations(fuzzwork);
        when(fuzzwork.fetchAggregates(any(), any())).thenThrow(new IllegalStateException("network down"));

        Quotes quotes = read(NOON.plusSeconds(86_400), MarketPlace.JITA, List.of(34));

        assertTrue(quotes.outdated());
        assertEquals(NOON, quotes.oldest());
        assertEquals(3.0, quotes.byType().get(34).price(PriceMode.SELL_MIN));
    }

    @Test
    void manyItemsAreReadInSmallerRequests() {
        when(fuzzwork.fetchAggregates(any(), any())).thenReturn(Map.of());
        List<Integer> types = IntStream.rangeClosed(1, 450).boxed().toList();

        Quotes quotes = read(NOON, MarketPlace.JITA, types);

        assertEquals(450, quotes.byType().size());
        verify(fuzzwork, times(3)).fetchAggregates(eq(MarketPlace.JITA), any());
        verify(fuzzwork).fetchAggregates(MarketPlace.JITA, IntStream.rangeClosed(401, 450).boxed().toList());
    }

    @Test
    void theHubsComeBeforeTheRegions() {
        assertEquals(List.of("Jita", "Amarr", "Dodixie", "Hek", "Rens"),
                MarketPlaces.hubs().stream().map(MarketPlace::name).toList());
        assertEquals(MarketPlace.JITA, MarketPlaces.all().getFirst());
        assertEquals(TradeHub.JITA.regionId(), MarketPlace.JITA.regionId());
        assertFalse(MarketPlace.JITA.isRegion());
        MarketPlace domain = MarketPlaces.byId("10000043").orElseThrow();
        assertEquals("Domain", domain.name());
        assertTrue(domain.isRegion());
        assertEquals(MarketPlace.JITA, MarketPlaces.byId("60003760").orElseThrow());
        assertTrue(MarketPlaces.byId("").isEmpty());
        assertTrue(MarketPlaces.regions().size() > 60);
    }
}
