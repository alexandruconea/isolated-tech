package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.ItemTypeDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.ItemType;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.PriceDay;
import com.evefarm.model.TypeInfo;
import com.evefarm.service.PriceHistoryService.Histories;
import com.evefarm.service.PriceListService.Item;
import com.evefarm.service.PriceListService.Row;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PriceListServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);
    private static final Item TRITANIUM = new Item(34, "Tritanium", 0.01);

    private final TypeNameCacheService names = mock(TypeNameCacheService.class);
    private final NpcCatalogService catalog = mock(NpcCatalogService.class);
    private final OreCatalogService ores = mock(OreCatalogService.class);
    private final PlanetCatalogService planets = mock(PlanetCatalogService.class);
    private SettingsDao settings;
    private ItemTypeDao itemTypes;
    private PriceListService service;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        itemTypes = new ItemTypeDao(database);
        when(ores.catalog()).thenReturn(OreCatalog.EMPTY);
        when(planets.catalog()).thenReturn(PlanetFixtures.everyRecipe());
        service = new PriceListService(settings, itemTypes, names, catalog, ores, planets);
    }

    private static List<PriceDay> days(int count, double first, double step) {
        return IntStream.range(0, count).mapToObj(i -> {
            double price = first + step * i;
            return new PriceDay(TODAY.minusDays(count - i), price, price, price, 60, 3);
        }).toList();
    }

    @Test
    void theOwnListKeepsTheLastAddedFirst() {
        service.add(34);
        service.add(587);
        service.add(34);
        assertEquals(List.of(587, 34), service.own());

        service.remove(587);
        service.remove(1);
        assertEquals(List.of(34), service.own());
        service.remove(34);
        assertEquals(List.of(), service.own());
    }

    @Test
    void aDamagedListKeepsWhatCanBeRead() {
        settings.set(SettingsDao.PRICE_LIST, "34, ,x,35,34,99999999999,-1");
        assertEquals(List.of(34, 35), service.own());

        settings.set(SettingsDao.PRICE_LIST, IntStream.range(1, 400).mapToObj(String::valueOf)
                .collect(Collectors.joining(",")));
        assertEquals(200, service.own().size());
    }

    @Test
    void theOwnListIsNamedFromTheKnownItems() {
        when(names.resolveType(anyInt())).thenAnswer(call -> new TypeInfo(call.getArgument(0),
                "Type " + call.getArgument(0), "Frigate", "Ship", 27_289));
        service.add(587);

        PriceCatalog known = service.catalog(PriceGroup.YOURS);
        assertEquals(List.of(new Item(587, "Type 587", 27_289)), service.items(PriceGroup.YOURS, known));
        verify(names).resolveTypes(List.of(587));
        assertEquals(List.of(), service.items(PriceGroup.MINERALS, known));
    }

    @Test
    void thePlanetaryDataIsOnlyDownloadedForItsOwnList() {
        service.catalog(PriceGroup.ORE);
        verify(ores).refreshIfStale();
        verify(planets, never()).refreshIfStale();

        List<Item> planetary = service.items(PriceGroup.PLANETARY, service.catalog(PriceGroup.PLANETARY));
        verify(planets).refreshIfStale();
        assertEquals(83, planetary.size());
    }

    @Test
    void anythingOnTheMarketCanBeLookedFor() {
        itemTypes.replaceAll(List.of(new ItemType(587, "Rifter", false)));

        assertEquals(List.of(new ItemType(587, "Rifter", false)), service.everythingOnTheMarket());
        verify(catalog).refreshIfStale();
    }

    @Test
    void aRowSumsUpTheLastDays() {
        Row row = PriceListService.row(TRITANIUM, days(45, 100, 1), TODAY);

        assertEquals(144, row.price());
        assertEquals(144.0 / 137 - 1, row.week(), 1e-9);
        assertEquals(144.0 / 114 - 1, row.month(), 1e-9);
        assertEquals(144 / 134.5 - 1, row.usual(), 1e-9);
        assertEquals(60, row.soldPerDay(), 1e-9);
        assertEquals(30, row.trend().size(), "only the last month is drawn");
        assertEquals(115, row.trend().getFirst());
    }

    @Test
    void anItemNobodyTradesHasAnEmptyRow() {
        List<Row> rows = PriceListService.rows(List.of(TRITANIUM), new Histories(List.of(34), Map.of(), Set.of(34)),
                TODAY);

        assertEquals(List.of(new Row(TRITANIUM, null, null, null, null, 0, List.of())), rows);
        assertNull(PriceListService.row(TRITANIUM, days(5, 10, 0), TODAY).week(), "no price that long ago");
    }
}
