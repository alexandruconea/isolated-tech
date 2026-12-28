package com.evefarm.service;

import com.evefarm.esi.EsiException;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.dto.MarketOrderDto;
import com.evefarm.model.MarketPlace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RegionOrdersTest {

    private static final long FORGE = 10_000_002L;
    private static final long DOMAIN = 10_000_043L;
    private static final int TRITANIUM = 34;
    private static final Instant NOON = Instant.parse("2026-12-28T12:00:00Z");
    private static final List<MarketOrderDto> FIRST = List.of(order(1));
    private static final List<MarketOrderDto> LATER = List.of(order(2));

    private final MarketsApi markets = mock(MarketsApi.class);
    private final Clock clock = mock(Clock.class);
    private final RegionOrders orders = new RegionOrders(markets, clock);

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOON);
        when(markets.listRegionOrders(FORGE, TRITANIUM)).thenReturn(FIRST, LATER);
    }

    private static MarketOrderDto order(long id) {
        return new MarketOrderDto(id, TRITANIUM, 1, 1, 4.5, false, null, null, 60_003_760L, null, 90, "region", null,
                null, null, false, null);
    }

    private RegionOrders.Read after(Duration time) {
        when(clock.instant()).thenReturn(NOON.plus(time));
        return orders.read(FORGE, TRITANIUM, false);
    }

    @Test
    void theOrdersAreReadAgainOnlyAfterFiveMinutes() {
        assertEquals(new RegionOrders.Read(FIRST, NOON), after(Duration.ZERO));
        assertEquals(new RegionOrders.Read(FIRST, NOON), after(Duration.ofSeconds(299)));

        assertEquals(new RegionOrders.Read(LATER, NOON.plusSeconds(300)), after(Duration.ofSeconds(300)));
        verify(markets, times(2)).listRegionOrders(FORGE, TRITANIUM);
    }

    @Test
    void theyAreReadAgainAtOnceWhenAskedFor() {
        after(Duration.ZERO);

        assertEquals(LATER, orders.read(FORGE, TRITANIUM, true).orders());
        assertEquals(LATER, after(Duration.ofSeconds(1)).orders());
    }

    @Test
    void everyRegionHasItsOwnOrdersButPlexHasOneMarket() {
        after(Duration.ZERO);
        orders.read(DOMAIN, TRITANIUM, false);
        after(Duration.ZERO);
        verify(markets, times(1)).listRegionOrders(FORGE, TRITANIUM);
        verify(markets, times(1)).listRegionOrders(DOMAIN, TRITANIUM);

        orders.read(FORGE, MarketPlace.PLEX, false);
        orders.read(DOMAIN, MarketPlace.PLEX, false);
        verify(markets, times(1)).listRegionOrders(anyLong(), eq(MarketPlace.PLEX));
    }

    @Test
    void anItemEveDoesntKnowHasNoOrders() {
        when(markets.listRegionOrders(DOMAIN, 1)).thenThrow(new EsiException(404, "Type not found"));

        assertEquals(List.of(), orders.read(DOMAIN, 1, false).orders());
    }

    @Test
    void whatWasReadStaysWhenEveDoesntAnswer() {
        after(Duration.ZERO);
        when(markets.listRegionOrders(anyLong(), anyInt())).thenThrow(new EsiException(503, "down"));

        assertThrows(EsiException.class, () -> orders.read(FORGE, TRITANIUM, true));
        assertEquals(FIRST, after(Duration.ofSeconds(10)).orders());
        assertThrows(EsiException.class, () -> after(Duration.ofSeconds(300)));
    }
}
