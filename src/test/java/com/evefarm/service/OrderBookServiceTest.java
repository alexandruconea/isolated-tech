package com.evefarm.service;

import com.evefarm.auth.AuthService;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.LocationCacheDao;
import com.evefarm.db.dao.MarketOrderDao;
import com.evefarm.esi.EsiException;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.SdeApi;
import com.evefarm.esi.UniverseApi;
import com.evefarm.esi.dto.MarketOrderDto;
import com.evefarm.esi.dto.StructureDto;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.MarketOrderEntry;
import com.evefarm.model.MarketOrderRow;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarMapFixture;
import com.evefarm.model.TradeHub;
import com.evefarm.service.OrderBookService.Book;
import com.evefarm.service.OrderBookService.Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrderBookServiceTest {

    private static final int TRITANIUM = 34;
    private static final long PILOT = 90_000_001L;
    private static final long TOWER = 1_028_858_195_912L;
    private static final long CLOSED_TOWER = 1_028_858_195_913L;
    private static final MarketPlace FORGE = MarketPlace.region(StarMapFixture.THE_FORGE, "The Forge");

    private final MarketsApi markets = mock(MarketsApi.class);
    private final UniverseApi universe = mock(UniverseApi.class);
    private final AuthService auth = mock(AuthService.class);
    private final CharacterService characters = mock(CharacterService.class);
    private LocationCacheDao locations;
    private MarketOrderDao ownOrders;
    private OrderBookService books;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(PILOT, "Trader", List.of(), "owner");
        locations = new LocationCacheDao(database);
        ownOrders = new MarketOrderDao(database);
        when(characters.listCharactersMainFirst()).thenReturn(List.of(new EveCharacter(PILOT, "Trader", List.of(),
                null)));
        when(auth.getValidAccessToken(PILOT)).thenReturn("token");
        books = books(StarMapFixture::newEden);
    }

    private OrderBookService books(Supplier<StarMap> stars) {
        return new OrderBookService(new RegionOrders(markets), stars, new JumpCounter(stars),
                new StructureNames(auth, characters,
                        new LocationNameCacheService(universe, mock(SdeApi.class), locations), locations), ownOrders);
    }

    private void onTheMarket(MarketOrderDto... orders) {
        when(markets.listRegionOrders(StarMapFixture.THE_FORGE, TRITANIUM)).thenReturn(List.of(orders));
    }

    private static MarketOrderDto sell(long id, double price, long system, long location) {
        return order(id, false, price, system, location, "region");
    }

    private static MarketOrderDto buy(long id, double price, long system, long location, String range) {
        return order(id, true, price, system, location, range);
    }

    private static MarketOrderDto order(long id, boolean buying, double price, Long system, long location,
                                        String range) {
        return new MarketOrderDto(id, TRITANIUM, 100 * id, 1_000 * id, price, buying, null, null, location,
                "2026-12-01T10:00:00Z", 90, range, buying ? 5L : 1L, null, system, false, null);
    }

    private static <T> List<T> each(List<Order> orders, Function<Order, T> what) {
        return orders.stream().map(what).toList();
    }

    @Test
    void aHubShowsWhatIsSoldThereAndTheBuyersWhoTakeItThere() {
        onTheMarket(sell(1, 4.5, StarMapFixture.JITA, StarMapFixture.JITA_STATION),
                sell(2, 4.2, StarMapFixture.JITA, StarMapFixture.JITA_STATION),
                sell(3, 3.0, StarMapFixture.JITA, StarMapFixture.JITA_WAREHOUSE),
                buy(4, 4.0, StarMapFixture.JITA, StarMapFixture.JITA_STATION, "station"),
                buy(5, 4.1, StarMapFixture.URLEN, 60_000_001L, "2"),
                buy(6, 4.15, StarMapFixture.URLEN, 60_000_001L, "1"));

        Book book = books.read(MarketPlace.JITA, TRITANIUM, false);

        assertEquals(List.of(2L, 1L), each(book.sellers(), Order::id));
        assertEquals(List.of(5L, 4L), each(book.buyers(), Order::id));
        assertEquals(List.of(2, 0), each(book.buyers(), Order::jumps));
        assertEquals(4.2, book.lowestSell());
        assertEquals(4.1, book.highestBuy());
        assertEquals(TradeHub.JITA, book.hub());
    }

    @Test
    void aRegionShowsEveryOrderWithItsJumpsFromTheHubOfTheRegion() {
        onTheMarket(sell(1, 4.5, StarMapFixture.URLEN, 60_000_001L),
                sell(2, 4.2, StarMapFixture.JITA, StarMapFixture.JITA_WAREHOUSE),
                buy(3, 3.0, StarMapFixture.PERIMETER, 60_000_002L, "station"),
                buy(4, 4.0, StarMapFixture.HOME_IN_DELVE, 60_000_003L, "region"));

        Book book = books.read(FORGE, TRITANIUM, false);

        assertEquals(List.of(2L, 1L), each(book.sellers(), Order::id));
        assertEquals(List.of(0, 2), each(book.sellers(), Order::jumps));
        assertEquals(List.of(4L, 3L), each(book.buyers(), Order::id));
        assertNull(book.buyers().getFirst().jumps(), "there is no way to it");
        assertEquals(1, book.buyers().getLast().jumps());
    }

    @Test
    void anOrderSaysAllAboutItself() {
        onTheMarket(buy(4, 4.0, StarMapFixture.JITA, StarMapFixture.JITA_STATION, "5"));

        Order order = books.read(FORGE, TRITANIUM, false).buyers().getFirst();

        assertEquals(new Order(4, 0, 400, 4.0, StarMapFixture.newEden().system(0), StarMapFixture.JITA_STATION,
                "Jita IV - Moon 4 - Caldari Navy Assembly Plant", "5", 5, Instant.parse("2027-03-01T10:00:00Z"), null),
                order);
        assertFalse(order.isYours());
    }

    @Test
    void yourOwnOrdersAreKnown() {
        ownOrders.saveForCharacter(PILOT, List.of(entry(1, MarketOrderRow.ACTIVE), entry(2, MarketOrderRow.CLOSED)));
        onTheMarket(sell(1, 4.5, StarMapFixture.JITA, StarMapFixture.JITA_STATION),
                sell(2, 4.6, StarMapFixture.JITA, StarMapFixture.JITA_STATION));

        List<Order> sellers = books.read(MarketPlace.JITA, TRITANIUM, false).sellers();

        assertEquals("Trader", sellers.getFirst().owner());
        assertTrue(sellers.getFirst().isYours());
        assertFalse(sellers.getLast().isYours());
    }

    private static MarketOrderEntry entry(long id, String state) {
        return new MarketOrderEntry(id, TRITANIUM, false, 4.5, 100, 100, null, StarMapFixture.JITA_STATION,
                "2026-12-01T10:00:00Z", 90, state, "region", null);
    }

    @Test
    void theNamesOfStructuresAreAskedForOnceAndShownWhenKnown() {
        onTheMarket(sell(1, 4.5, StarMapFixture.PERIMETER, TOWER),
                sell(2, 4.6, StarMapFixture.JITA, CLOSED_TOWER),
                sell(3, 4.7, StarMapFixture.JITA, StarMapFixture.JITA_STATION));
        when(universe.getStructure(TOWER, "token")).thenReturn(new StructureDto("Perimeter - Trading Tower",
                StarMapFixture.PERIMETER, 35_834L));
        when(universe.getStructure(CLOSED_TOWER, "token")).thenThrow(new EsiException(403, "Forbidden"));

        Book first = books.read(FORGE, TRITANIUM, false);
        assertEquals(List.of("Player structure in Perimeter", "Player structure in Jita",
                "Jita IV - Moon 4 - Caldari Navy Assembly Plant"), each(first.sellers(), Order::place));
        assertEquals(List.of(TOWER, CLOSED_TOWER), first.unnamed());

        Book named = books.withMoreNames(first).orElseThrow();
        assertEquals(List.of("Perimeter - Trading Tower", "Player structure in Jita"),
                each(named.sellers().subList(0, 2), Order::place));
        assertEquals(List.of(CLOSED_TOWER), named.unnamed());

        assertEquals(Optional.empty(), books.withMoreNames(named), "it was refused a moment ago");
        verify(universe, times(2)).getStructure(anyLong(), any());
        verify(markets, times(1)).listRegionOrders(StarMapFixture.THE_FORGE, TRITANIUM);
    }

    @Test
    void notMoreThanAFewStructuresAreAskedForAtOnce() {
        List<MarketOrderDto> orders = new ArrayList<>();
        LongStream.range(0, 50).forEach(i -> orders.add(sell(i + 1, 4.5 + i, StarMapFixture.JITA, TOWER + i)));
        onTheMarket(orders.toArray(MarketOrderDto[]::new));
        when(universe.getStructure(anyLong(), any())).thenThrow(new EsiException(403, "Forbidden"));

        Book book = books.read(FORGE, TRITANIUM, false);
        books.withMoreNames(book);

        verify(universe, times(StructureNames.MOST_QUESTIONS)).getStructure(anyLong(), any());
        verify(universe).getStructure(TOWER + 19, "token");
        books.withMoreNames(book);
        verify(universe).getStructure(TOWER + 39, "token");
    }

    @Test
    void withoutACharacterOrItsLoginTheStructuresStayUnnamed() {
        onTheMarket(sell(1, 4.5, StarMapFixture.PERIMETER, TOWER));
        Book book = books.read(FORGE, TRITANIUM, false);

        when(auth.getValidAccessToken(PILOT)).thenThrow(new IllegalStateException("log in again"));
        assertEquals(Optional.empty(), books.withMoreNames(book));
        when(characters.listCharactersMainFirst()).thenReturn(List.of());
        assertEquals(Optional.empty(), books.withMoreNames(book));
        verifyNoInteractions(universe);
    }

    @Test
    void plexIsSoldEverywhereWhicheverPlaceIsChosen() {
        MarketPlace amarr = MarketPlace.of(TradeHub.AMARR);
        when(markets.listRegionOrders(anyLong(), eq(MarketPlace.PLEX))).thenReturn(List.of(
                sell(1, 5_700_000, StarMapFixture.JITA, StarMapFixture.JITA_STATION),
                sell(2, 5_600_000, StarMapFixture.AMARR, StarMapFixture.AMARR_STATION)));

        Book book = books.read(amarr, MarketPlace.PLEX, false);

        assertEquals(List.of(0, 3), each(book.sellers(), Order::jumps), "counted from Amarr");
        assertEquals("New Eden", book.market().name());
        assertEquals(amarr, book.asked());
    }

    @Test
    void theOrdersAreShownWithoutAStarMapToo() {
        onTheMarket(sell(1, 4.5, StarMapFixture.JITA, StarMapFixture.JITA_STATION),
                order(2, false, 4.6, null, StarMapFixture.JITA_STATION, "region"));

        Book book = books(() -> {
            throw new IllegalStateException("offline");
        }).read(MarketPlace.JITA, TRITANIUM, false);

        assertEquals(List.of("Unknown place", "Unknown place"), each(book.sellers(), Order::place));
        assertNull(book.sellers().getFirst().jumps());
        assertNull(book.sellers().getFirst().system());
    }

    @Test
    void aMarketWithoutOrdersHasNoPrices() {
        onTheMarket();

        Book book = books.read(MarketPlace.region(10_000_060L, "Delve"), TRITANIUM, false);

        assertNull(book.lowestSell());
        assertNull(book.highestBuy());
        assertEquals(TradeHub.JITA, book.hub(), "a region without a hub is measured from Jita");
        assertEquals(TradeHub.AMARR, books.read(MarketPlace.region(StarMapFixture.DOMAIN, "Domain"), TRITANIUM, false)
                .hub());
    }
}
