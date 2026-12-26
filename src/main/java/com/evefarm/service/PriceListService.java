package com.evefarm.service;

import com.evefarm.db.dao.ItemTypeDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.ItemType;
import com.evefarm.model.PriceDay;
import com.evefarm.model.TypeInfo;
import com.evefarm.service.PriceHistoryService.Histories;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public final class PriceListService {

    public static final int WEEK = 7;
    public static final int MONTH = 30;
    public static final int DAYS_READ = MONTH + 15;
    private static final int MOST_OWN = 200;

    private final SettingsDao settingsDao;
    private final ItemTypeDao itemTypeDao;
    private final TypeNameCacheService typeNameCacheService;
    private final NpcCatalogService npcCatalogService;
    private final OreCatalogService oreCatalogService;
    private final PlanetCatalogService planetCatalogService;

    public record Item(int typeId, String name, double volume) {
    }

    public record Row(Item item, Double price, Double week, Double month, Double usual, double soldPerDay,
                      List<Double> trend) {
    }

    public PriceListService(SettingsDao settingsDao, ItemTypeDao itemTypeDao,
                            TypeNameCacheService typeNameCacheService, NpcCatalogService npcCatalogService,
                            OreCatalogService oreCatalogService, PlanetCatalogService planetCatalogService) {
        this.settingsDao = settingsDao;
        this.itemTypeDao = itemTypeDao;
        this.typeNameCacheService = typeNameCacheService;
        this.npcCatalogService = npcCatalogService;
        this.oreCatalogService = oreCatalogService;
        this.planetCatalogService = planetCatalogService;
    }

    public PriceCatalog catalog(PriceGroup wanted) {
        oreCatalogService.refreshIfStale();
        if (wanted == PriceGroup.PLANETARY) {
            planetCatalogService.refreshIfStale();
        }
        return new PriceCatalog(oreCatalogService.catalog(), new PlanetChains(planetCatalogService.catalog()));
    }

    public List<Item> items(PriceGroup group, PriceCatalog catalog) {
        if (group != PriceGroup.YOURS) {
            return group.items(catalog);
        }
        List<Integer> own = own();
        typeNameCacheService.resolveTypes(own);
        return own.stream().map(typeNameCacheService::resolveType).map(PriceListService::item).toList();
    }

    private static Item item(TypeInfo type) {
        return new Item(type.typeId(), type.name(), type.volume());
    }

    public List<ItemType> everythingOnTheMarket() {
        npcCatalogService.refreshIfStale();
        return itemTypeDao.listAll();
    }

    public List<Integer> own() {
        return Arrays.stream(settingsDao.getOrDefault(SettingsDao.PRICE_LIST, "").split(","))
                .map(String::strip).filter(id -> id.matches("\\d{1,9}")).map(Integer::valueOf).distinct()
                .limit(MOST_OWN).toList();
    }

    public void add(int typeId) {
        List<Integer> own = new ArrayList<>(own());
        if (!own.contains(typeId)) {
            own.addFirst(typeId);
            save(own);
        }
    }

    public void remove(int typeId) {
        List<Integer> own = new ArrayList<>(own());
        own.remove(Integer.valueOf(typeId));
        save(own);
    }

    private void save(List<Integer> own) {
        settingsDao.set(SettingsDao.PRICE_LIST, own.stream().map(String::valueOf).collect(Collectors.joining(",")));
    }

    public static List<Row> rows(List<Item> items, Histories histories, LocalDate today) {
        return items.stream().map(item -> row(item, histories.of(item.typeId()), today)).toList();
    }

    static Row row(Item item, List<PriceDay> history, LocalDate today) {
        List<PriceDay> days = PriceTrend.withoutOutliers(history);
        List<PriceDay> month = PriceTrend.since(days, today.minusDays(MONTH));
        Double price = days.isEmpty() ? null : days.getLast().average();
        Double usual = PriceTrend.averageOf(days, PriceTrend.LONG_AVERAGE);
        return new Row(item, price, PriceTrend.change(days, WEEK), PriceTrend.change(days, MONTH),
                usual == null || usual <= 0 ? null : price / usual - 1,
                PriceTrend.since(history, today.minusDays(MONTH)).stream().mapToDouble(PriceDay::volume).sum() / MONTH,
                month.stream().map(PriceDay::average).toList());
    }
}
