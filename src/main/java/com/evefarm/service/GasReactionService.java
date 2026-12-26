package com.evefarm.service;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.IndustryActivity;
import com.evefarm.model.ItemKind;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreKind;
import com.evefarm.model.SolarSystem;
import com.evefarm.model.TypeQuantity;
import com.evefarm.service.IndustryCalculator.Facility;
import com.evefarm.service.IndustryCalculator.Security;
import com.evefarm.service.IndustryCalculator.Structure;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.OreValues.Sale;
import com.evefarm.service.OreValues.Terms;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class GasReactionService {

    private static final MarketPrice BUYING = MarketPrice.SELL_PERCENTILE;

    private final IndustryCatalogService industryCatalogService;
    private final IndustryMarketService industryMarketService;
    private final SettingsDao settingsDao;

    public record Site(SolarSystem system, Facility facility, double costIndex, Map<Integer, Double> adjustedPrices) {

        public boolean reacts() {
            return system != null && facility.security() != Security.HIGH;
        }
    }

    public record Ingredient(int typeId, String name, double quantity) {
    }

    public record Reactions(List<IndustryActivity> recipes, Map<Integer, String> names,
                            Map<Integer, ItemKind> kinds, Site site) {

        public static final Reactions NONE = new Reactions(List.of(), Map.of(), Map.of(),
                new Site(null, new Facility(Structure.ATHANOR, List.of(), Security.HIGH, 0), 0, Map.of()));

        private String name(int typeId) {
            return names.getOrDefault(typeId, "Type #" + typeId);
        }
    }

    public record Row(int productId, String product, List<Ingredient> gases, List<Ingredient> others,
                      Duration runTime, double runs, double units, Sale sells, Double othersCost, double jobFee,
                      Sale gasSold, double volume, Double soldPerDay) {

        public Double costs() {
            return othersCost == null ? null : othersCost + jobFee;
        }

        public Sale reacted() {
            return sells.value() == null || costs() == null ? Sale.NONE
                    : new Sale(sells.value() - costs(), sells.doubt());
        }

        public Double difference() {
            return reacted().value() == null || gasSold.value() == null ? null
                    : reacted().value() - gasSold.value();
        }

        public Double perCubicMetre() {
            return reacted().value() == null || volume <= 0 ? null : reacted().value() / volume;
        }
    }

    public GasReactionService(IndustryCatalogService industryCatalogService,
                              IndustryMarketService industryMarketService, SettingsDao settingsDao) {
        this.industryCatalogService = industryCatalogService;
        this.industryMarketService = industryMarketService;
        this.settingsDao = settingsDao;
    }

    public Reactions read(OreCatalog catalog) {
        industryCatalogService.refreshIfStale();
        List<IndustryActivity> recipes = industryCatalogService.reactionsUsing(gases(catalog)).stream()
                .filter(recipe -> recipe.product() != null).toList();
        Set<Integer> types = types(recipes);
        return new Reactions(recipes, industryCatalogService.names(types), recipes.stream()
                .map(recipe -> recipe.product().typeId()).distinct()
                .collect(Collectors.toMap(typeId -> typeId,
                        typeId -> industryCatalogService.kind(typeId).orElse(ItemKind.UNKNOWN))), site());
    }

    private Site site() {
        SolarSystem system = industryCatalogService
                .findSystem(settingsDao.getOrDefault(SettingsDao.INDUSTRY_SYSTEM, "")).orElse(null);
        Structure refinery = settingsDao.getEnum(SettingsDao.INDUSTRY_REFINERY, Structure.class)
                .filter(Structure.REACTION_SITES::contains).orElse(Structure.ATHANOR);
        Facility facility = new Facility(refinery, StructureRigs.parse(
                settingsDao.getOrDefault(SettingsDao.INDUSTRY_RIGS + refinery.name(), ""), refinery),
                system == null ? Security.HIGH : Security.of(system.roundedSecurity()),
                Math.clamp(settingsDao.getDouble(SettingsDao.INDUSTRY_FACILITY_TAX, 0), 0, 100) / 100);
        return new Site(system, facility,
                system == null ? 0 : industryMarketService.costIndex(system.systemId(), "reaction"),
                industryMarketService.adjustedPrices());
    }

    private static Set<Integer> gases(OreCatalog catalog) {
        return catalog.ores().values().stream().filter(ore -> ore.kind() == OreKind.GAS).map(Ore::typeId)
                .collect(Collectors.toSet());
    }

    private static Set<Integer> types(Collection<IndustryActivity> recipes) {
        Set<Integer> types = new HashSet<>();
        for (IndustryActivity recipe : recipes) {
            types.add(recipe.product().typeId());
            recipe.materials().forEach(material -> types.add(material.typeId()));
        }
        return types;
    }

    public static Set<Integer> pricedTypes(Reactions reactions, OreCatalog catalog) {
        Set<Integer> types = types(reactions.recipes());
        types.addAll(OreValues.pricedTypes(types.stream().map(catalog.ores()::get)
                .filter(ore -> ore != null && ore.kind() == OreKind.GAS).toList()));
        return types;
    }

    public static List<Row> rows(Reactions reactions, OreCatalog catalog, Prices prices, Refining refining,
                                 Terms terms) {
        return reactions.recipes().stream()
                .map(recipe -> row(recipe, reactions, catalog, prices, refining, terms))
                .filter(row -> row.volume() > 0)
                .sorted(Comparator.comparing(Row::perCubicMetre, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Row::product))
                .toList();
    }

    private static Row row(IndustryActivity recipe, Reactions reactions, OreCatalog catalog, Prices prices,
                           Refining refining, Terms terms) {
        TypeQuantity product = recipe.product();
        Facility facility = reactions.site().facility();
        ItemKind kind = reactions.kinds().getOrDefault(product.typeId(), ItemKind.UNKNOWN);
        double materialMultiplier = facility.materialMultiplier(kind);
        List<Ingredient> gases = new ArrayList<>();
        List<Ingredient> others = new ArrayList<>();
        double gasVolume = 0;
        for (TypeQuantity material : recipe.materials()) {
            Ore ore = catalog.ores().get(material.typeId());
            boolean gas = ore != null && ore.kind() == OreKind.GAS;
            double quantity = Math.max(1, material.quantity() * materialMultiplier);
            (gas ? gases : others).add(new Ingredient(material.typeId(), reactions.name(material.typeId()), quantity));
            gasVolume += gas ? quantity * ore.volume() : 0;
        }
        double runs = gasVolume <= 0 ? 0 : terms.volume() / gasVolume;
        double units = product.quantity() * runs;
        double jobFee = runs * facility.jobFee(IndustryCalculator.estimatedItemValue(recipe.materials(), 1,
                reactions.site().adjustedPrices()), reactions.site().costIndex());
        return new Row(product.typeId(), reactions.name(product.typeId()), List.copyOf(gases), List.copyOf(others),
                Duration.ofSeconds(Math.round(recipe.timeSeconds() * facility.timeMultiplier(kind))), runs, units,
                OreValues.sale(product.typeId(), units, prices, terms.price()).less(terms.fees()),
                cost(others, runs, prices), jobFee, sold(gases, runs, catalog, prices, refining, terms),
                terms.volume(), prices.soldPerDay(product.typeId()));
    }

    private static Double cost(List<Ingredient> others, double runs, Prices prices) {
        double cost = 0;
        for (Ingredient other : others) {
            Double each = prices.price(other.typeId(), BUYING);
            if (each == null) {
                return null;
            }
            cost += each * other.quantity() * runs;
        }
        return cost;
    }

    private static Sale sold(List<Ingredient> gases, double runs, OreCatalog catalog, Prices prices,
                             Refining refining, Terms terms) {
        double total = 0;
        String doubt = null;
        for (Ingredient gas : gases) {
            Ore ore = catalog.ores().get(gas.typeId());
            OreValues.Row sold = OreValues.row(ore, catalog, prices, refining, new Terms(terms.price(),
                    gas.quantity() * runs * ore.volume(), 0, terms.fees()));
            Double value = sold.best() != null ? sold.best() : sold.raw().value();
            if (value == null) {
                return Sale.NONE;
            }
            total += value;
            if (sold.best() == null) {
                doubt = ore.name() + ": " + Character.toLowerCase(sold.raw().doubt().charAt(0))
                        + sold.raw().doubt().substring(1);
            }
        }
        return new Sale(total, doubt);
    }
}
