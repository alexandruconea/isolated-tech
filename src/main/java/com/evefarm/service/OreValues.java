package com.evefarm.service;

import com.evefarm.model.MarketPrice;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreKind;
import com.evefarm.model.OrePlace;
import com.evefarm.model.OrePlace.Empire;
import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.SellingFees;
import com.evefarm.service.MarketPriceService.Prices;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class OreValues {

    public static final int BATCH_UNITS = 100;
    private static final double MOST_DOUBTFUL = 0.25;

    public enum Way {
        REFINE("Refine"),
        RAW("Raw"),
        COMPRESSED("Compressed");

        private final String label;

        Way(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public record Terms(MarketPrice price, double volume, double cubicMetresPerMinute, double fees) {
    }

    public record Sale(Double value, String doubt) {

        static final Sale NONE = new Sale(null, null);

        public boolean counts() {
            return value != null && doubt == null;
        }

        Sale less(double share) {
            return value == null ? this : new Sale(value * (1 - share), doubt);
        }
    }

    public record Row(Ore ore, List<OrePlace> places, double units, double refiningYield,
                      Map<Integer, Double> materials, Sale refined, Sale raw, Sale compressed, Sale batch,
                      Double decompressed, Way way, Double best, double volume, double cubicMetresPerMinute,
                      Double soldPerDay) {

        public Double perCubicMetre() {
            return best == null || volume <= 0 ? null : best / volume;
        }

        public Double perHour() {
            return best == null || volume <= 0 || cubicMetresPerMinute <= 0 ? null
                    : best / volume * cubicMetresPerMinute * 60;
        }
    }

    public record Choice(Set<Space> spaces, Empire empire, boolean improved) {

        public boolean everywhere() {
            return empire == null && spaces.size() == Space.values().length;
        }
    }

    public static double fees(SellingFees fees, MarketPrice price) {
        return price.isBuy() ? fees.salesTax() : fees.sellOrderRate();
    }

    public static boolean isWorthShowing(Ore ore) {
        return ore.onMarket() && ore.name() != null
                && (ore.kind() == OreKind.GAS || !ore.materials().isEmpty());
    }

    public static List<Ore> chosen(Collection<Ore> ores, OreKind kind, Choice choice) {
        List<Ore> ofKind = ores.stream().filter(ore -> ore.kind() == kind && isWorthShowing(ore)).toList();
        Set<Integer> improved = choice.improved() ? Set.of() : improved(ofKind);
        return ofKind.stream()
                .filter(ore -> !improved.contains(ore.typeId()))
                .filter(ore -> choice.everywhere() || OreFacts.places(ore).stream()
                        .anyMatch(place -> choice.spaces().contains(place.space())
                                && (choice.empire() == null || place.isNear(choice.empire()))))
                .toList();
    }

    static Set<Integer> improved(Collection<Ore> ores) {
        Map<Integer, List<Ore>> families = ores.stream().collect(Collectors.groupingBy(Ore::groupId));
        Set<Integer> improved = new HashSet<>();
        for (Ore ore : ores) {
            if (families.get(ore.groupId()).stream().anyMatch(plain -> plain.name().length() < ore.name().length()
                    && ore.name().contains(plain.name()) && contents(plain) < contents(ore))) {
                improved.add(ore.typeId());
            }
        }
        return improved;
    }

    private static long contents(Ore ore) {
        return ore.materials().values().stream().mapToLong(Long::longValue).sum();
    }

    public static Set<Integer> pricedTypes(Collection<Ore> ores) {
        Set<Integer> types = new HashSet<>();
        for (Ore ore : ores) {
            types.add(ore.typeId());
            types.addAll(ore.materials().keySet());
            if (ore.compressedTypeId() != null) {
                types.add(ore.compressedTypeId());
            }
            if (ore.batchTypeId() != null) {
                types.add(ore.batchTypeId());
            }
        }
        return types;
    }

    public static Row row(Ore ore, OreCatalog catalog, Prices prices, Refining refining, Terms terms) {
        double units = ore.volume() <= 0 ? 0 : terms.volume() / ore.volume();
        double yield = refining.yieldOf(ore);
        Map<Integer, Double> materials = new LinkedHashMap<>();
        ore.materials().forEach((typeId, quantity) ->
                materials.put(typeId, units / ore.portionSize() * quantity * yield));
        Sale refined = refined(materials, catalog, prices, terms.price()).less(refining.tax()).less(terms.fees());
        Sale raw = sale(ore.typeId(), units, prices, terms.price()).less(terms.fees());
        Sale compressed = sale(ore.compressedTypeId(), units, prices, terms.price()).less(terms.fees());
        Sale batch = sale(ore.batchTypeId(), units / BATCH_UNITS, prices, terms.price()).less(terms.fees());
        Double decompressed = ore.kind() != OreKind.GAS || raw.value() == null ? null : raw.value() * yield;

        Way way = null;
        Double best = null;
        for (Way each : Way.values()) {
            Sale sale = switch (each) {
                case REFINE -> refined;
                case RAW -> raw;
                case COMPRESSED -> compressed;
            };
            if (sale.counts() && (best == null || sale.value() > best)) {
                best = sale.value();
                way = each;
            }
        }
        return new Row(ore, OreFacts.places(ore), units, yield, materials, refined, raw, compressed, batch,
                decompressed, way, best, terms.volume(), terms.cubicMetresPerMinute(), soldPerDay(ore, prices));
    }

    static Sale sale(Integer typeId, double units, Prices prices, MarketPrice price) {
        Double each = prices.price(typeId, price);
        return each == null ? Sale.NONE : new Sale(each * units, prices.doubt(typeId, price, units));
    }

    static Sale refined(Map<Integer, ? extends Number> materials, OreCatalog catalog, Prices prices,
                        MarketPrice price) {
        Double total = null;
        double doubtful = 0;
        double worst = 0;
        String doubt = null;
        for (Map.Entry<Integer, ? extends Number> material : materials.entrySet()) {
            Sale sale = sale(material.getKey(), material.getValue().doubleValue(), prices, price);
            if (sale.value() == null) {
                continue;
            }
            total = (total == null ? 0 : total) + sale.value();
            if (sale.doubt() != null) {
                doubtful += sale.value();
                if (sale.value() > worst) {
                    worst = sale.value();
                    doubt = catalog.materialName(material.getKey()) + ": "
                            + Character.toLowerCase(sale.doubt().charAt(0)) + sale.doubt().substring(1);
                }
            }
        }
        return total == null ? Sale.NONE : new Sale(total, doubtful > total * MOST_DOUBTFUL ? doubt : null);
    }

    static Sale total(List<Sale> sales) {
        double total = 0;
        double doubtful = 0;
        for (Sale sale : sales) {
            if (sale.value() != null) {
                total += sale.value();
                doubtful += sale.doubt() == null ? 0 : sale.value();
            }
        }
        return new Sale(total, doubtful > total * MOST_DOUBTFUL
                ? "Much of it comes from prices that can't be trusted: the gray ones below" : null);
    }

    private static Double soldPerDay(Ore ore, Prices prices) {
        Double raw = prices.soldPerDay(ore.typeId());
        Double compressed = prices.soldPerDay(ore.compressedTypeId());
        if (raw == null && compressed == null) {
            return null;
        }
        return ((raw == null ? 0 : raw) + (compressed == null ? 0 : compressed)) * ore.volume();
    }

    private OreValues() {
    }
}
