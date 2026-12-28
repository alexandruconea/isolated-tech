package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.ItemTypeDao;
import com.evefarm.db.dao.MarketQuoteDao;
import com.evefarm.db.dao.NpcTypeDao;
import com.evefarm.db.dao.OreDao;
import com.evefarm.db.dao.PriceHistoryDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.TypeCacheDao;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.esi.FuzzworkApi;
import com.evefarm.esi.LoyaltyApi;
import com.evefarm.model.ItemType;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.NpcType;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreFixture;
import com.evefarm.model.PriceDay;
import com.evefarm.model.TradeHub;
import com.evefarm.model.TypeInfo;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.MarketPlaces;
import com.evefarm.service.OreValues;
import org.mockito.MockedConstruction;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntToDoubleFunction;
import java.util.stream.IntStream;

import static org.mockito.Mockito.mockConstruction;

final class SavedMarket {

    static final int RIFTER = 587;
    static final OreCatalog CATALOG = OreFixture.catalog(OreFixture.VELDSPAR, OreFixture.SCORDITE, OreFixture.OMBER,
            OreFixture.CLEAR_ICICLE, OreFixture.ZEOLITES, OreFixture.FULLERITE_C50);
    private static final double OF_THE_REST = 1;
    private static final Map<Integer, Double> PRICES = Map.of(34, 4.0, 35, 20.0, 36, 50.0, 37, 30.0, 1230, 9.0,
            62516, 7.0, 62520, 80.0, RIFTER, 400_000.0);
    private static final Map<TradeHub, Double> AGAINST_JITA = Map.of(TradeHub.JITA, 1.0, TradeHub.AMARR, 1.25,
            TradeHub.DODIXIE, 1.5, TradeHub.RENS, 0.5, TradeHub.HEK, 1.0);

    static AppContext open() {
        return open(database -> {
        });
    }

    static AppContext open(Consumer<Database> alsoSave) {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        save(database);
        alsoSave.accept(database);
        try (MockedConstruction<EsiHttpClient> ignoredClient = mockConstruction(EsiHttpClient.class);
             MockedConstruction<FuzzworkApi> ignoredData = mockConstruction(FuzzworkApi.class);
             MockedConstruction<LoyaltyApi> ignoredApi = mockConstruction(LoyaltyApi.class);
             MockedConstruction<ItemIconService> ignoredIcons = mockConstruction(ItemIconService.class)) {
            return new AppContext(database);
        }
    }

    private static void save(Database database) {
        SettingsDao settings = new SettingsDao(database);
        Instant now = Instant.now();
        new OreDao(database).replaceAll(CATALOG);
        settings.set(SettingsDao.ORE_CATALOG_IMPORTED_AT, now.toString());
        new NpcTypeDao(database).replaceAll(List.of(new NpcType(1, "Pithi Arrogator", 1, "Asteroid Frigate")));
        new ItemTypeDao(database).replaceAll(List.of(new ItemType(RIFTER, "Rifter", false),
                new ItemType(34, "Tritanium", false), new ItemType(62516, "Compressed Veldspar", false)));
        settings.set(SettingsDao.NPC_CATALOG_IMPORTED_AT, now.toString());
        new TypeCacheDao(database).upsert(new TypeInfo(RIFTER, "Rifter", "Frigate", "Ship", 27_289), 25, 6);

        Set<Integer> types = new HashSet<>(OreValues.pricedTypes(CATALOG.ores().values()));
        types.add(RIFTER);
        prices(database, types, typeId -> PRICES.getOrDefault(typeId, OF_THE_REST));
    }

    static void prices(Database database, Set<Integer> types, IntToDoubleFunction price) {
        Instant now = Instant.now();
        MarketQuoteDao quotes = new MarketQuoteDao(database);
        PriceHistoryDao histories = new PriceHistoryDao(database);
        AGAINST_JITA.forEach((hub, factor) -> {
            MarketPlace place = MarketPlace.of(hub);
            List<MarketQuote> here = types.stream()
                    .map(typeId -> quote(typeId, price.applyAsDouble(typeId) * factor, now)).toList();
            quotes.save(place.id(), here);
            quotes.save(MarketPlaces.regionOf(place).id(), here);
            Map<Integer, List<PriceDay>> days = new HashMap<>();
            types.forEach(typeId -> days.put(typeId, days(price.applyAsDouble(typeId) * factor)));
            histories.save(place.regionId(), days, now.plus(1, ChronoUnit.DAYS));
        });
    }

    private static MarketQuote quote(int typeId, double price, Instant now) {
        double buy = price * 0.9;
        return new MarketQuote(typeId, price, price, price, price, buy, buy, buy, buy, 1e12, 1e12, 20, 20,
                now.plus(1, ChronoUnit.HOURS));
    }

    private static List<PriceDay> days(double price) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        return IntStream.rangeClosed(1, 60).mapToObj(ago -> new PriceDay(today.minusDays(61 - ago), price,
                price * 1.1, price * 0.9, 1_000_000_000, 900)).toList();
    }

    private SavedMarket() {
    }
}
