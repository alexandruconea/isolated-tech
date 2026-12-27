package com.evefarm.service;

import com.evefarm.auth.AuthService;
import com.evefarm.db.dao.MarketOrderDao;
import com.evefarm.db.dao.WalletJournalDao;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.dto.MarketOrderDto;
import com.evefarm.model.MarketOrderEntry;
import com.evefarm.model.MarketOrderRow;
import com.evefarm.model.OrderCompetition;
import com.evefarm.model.PriceMode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MarketOrderServiceTest {

    private static final long PILOT = 1;
    private static final int TRITANIUM = 34;
    private static final String ISSUED = "2026-10-01T00:00:00Z";

    private final AuthService auth = mock(AuthService.class);
    private final MarketsApi markets = mock(MarketsApi.class);
    private final TypeNameCacheService types = mock(TypeNameCacheService.class);
    private final LocationNameCacheService locations = mock(LocationNameCacheService.class);
    private final MarketOrderDao orders = mock(MarketOrderDao.class);
    private final PriceService prices = mock(PriceService.class);
    private final MarketWatchService watch = mock(MarketWatchService.class);
    private final WalletJournalDao journal = mock(WalletJournalDao.class);
    private final MarketOrderService service = new MarketOrderService(auth, markets, types, locations, orders, prices,
            watch, journal);

    private static MarketOrderRow sellOrder(long orderId) {
        return order(orderId, MarketOrderRow.ACTIVE, ISSUED);
    }

    private static MarketOrderRow order(long orderId, String state, String issued) {
        return new MarketOrderRow(orderId, PILOT, "Pilot", TRITANIUM, "Tritanium", null, null, false, state,
                5.0, 10, 10, null, 60008494L, "Amarr", issued, 90, "station", null, 0.01, null,
                null, null, null, null, null, null, null, null, false);
    }

    @Test
    void outbidComesFromTheLatestCheckAtTheOrdersStation() {
        when(orders.listRows(false)).thenReturn(List.of(sellOrder(1), sellOrder(2), sellOrder(3)));
        when(watch.latestResults()).thenReturn(Map.of(
                1L, new OrderCompetition(1, 4.5, true, Instant.now()),
                2L, new OrderCompetition(2, null, false, Instant.now())));

        List<MarketOrderRow> rows = service.getOrderRows(false, List.of());

        assertEquals(Boolean.TRUE, rows.get(0).outbid());
        assertEquals(4.5, rows.get(0).competitorPrice());
        assertEquals(Boolean.FALSE, rows.get(1).outbid());
        assertNull(rows.get(1).competitorPrice());
        assertNull(rows.get(2).outbid(), "an order that wasn't checked lately shows nothing");
    }

    @Test
    void anOpenOrderIsComparedWithTheMarketAndEveryOrderShowsTheFeePaidForIt() {
        when(orders.listRows(true)).thenReturn(List.of(sellOrder(1), order(2, "expired", "2026-09-01T00:00:00Z")));
        when(prices.getUnitPrices()).thenReturn(Map.of(TRITANIUM, 4.0));
        when(prices.getUnitPrices(PriceMode.SELL_MIN)).thenReturn(Map.of(TRITANIUM, 4.5));
        when(prices.getUnitPrices(PriceMode.BUY_MAX)).thenReturn(Map.of(TRITANIUM, 3.5));
        when(journal.findByRefType(PILOT, "brokers_fee")).thenReturn(List.of(
                new WalletJournalDao.DatedAmount(ISSUED, -0.5),
                new WalletJournalDao.DatedAmount("2026-09-01T00:00:01Z", -1)));

        List<MarketOrderRow> rows = service.getOrderRows(true, List.of());

        assertEquals(new MarketOrderRow(1, PILOT, "Pilot", TRITANIUM, "Tritanium", null, null, false,
                MarketOrderRow.ACTIVE, 5.0, 10, 10, null, 60008494L, "Amarr", ISSUED, 90, "station", null, 0.01, 4.0,
                4.5, 3.5, 25.0, 1.0, null, null, 0.5, 1.0, false), rows.getFirst());
        assertEquals(new MarketOrderRow(2, PILOT, "Pilot", TRITANIUM, "Tritanium", null, null, false, "expired", 5.0,
                10, 10, null, 60008494L, "Amarr", "2026-09-01T00:00:00Z", 90, "station", null, 0.01, null, null, null,
                null, null, null, null, 1.0, 2.0, false), rows.getLast());
    }

    private static MarketOrderDto read(long orderId, int typeId, String state, long place) {
        return new MarketOrderDto(orderId, typeId, 60, 100, 4.5, true, 270.0, state, place, ISSUED, 90, "station", 5L,
                10000002L, null, false, null);
    }

    private static MarketOrderEntry saved(long orderId, int typeId, String state, long place) {
        return new MarketOrderEntry(orderId, typeId, true, 4.5, 60, 100, 270.0, place, ISSUED, 90, state, "station",
                5L);
    }

    @Test
    void theOpenOrdersAndTheOldOnesAreSavedOnceTheirItemsAndPlacesAreKnown() {
        when(auth.getValidAccessToken(PILOT)).thenReturn("token");
        when(markets.listCharacterOrders(PILOT, "token")).thenReturn(List.of(read(1, 34, null, 60003760L)));
        when(markets.listCharacterOrderHistory(PILOT, "token")).thenReturn(List.of(
                read(2, 35, "cancelled", 60003760L), read(3, 34, null, 60008494L)));

        service.refreshOrdersForCharacter(PILOT);

        var steps = inOrder(types, locations, orders);
        steps.verify(types).resolveTypes(Set.of(34, 35));
        steps.verify(locations).resolveLocations(Set.of(60003760L, 60008494L), PILOT, "token");
        steps.verify(orders).saveForCharacter(PILOT, List.of(saved(1, 34, MarketOrderRow.ACTIVE, 60003760L),
                saved(2, 35, "cancelled", 60003760L), saved(3, 34, MarketOrderRow.CLOSED, 60008494L)));
    }
}
