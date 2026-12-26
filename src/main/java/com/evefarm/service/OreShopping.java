package com.evefarm.service;

import com.evefarm.model.MarketPrice;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreMaterial;
import com.evefarm.service.MarketPriceService.Prices;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class OreShopping {

    private static final MarketPrice BUYING = MarketPrice.SELL_PERCENTILE;
    private static final double UNMET_COST = 1_000;
    private static final double FEWER_ORES_COST = 0.002;
    private static final double TINY = 1e-9;
    private static final int MOST_PIVOTS = 20_000;

    public record Offer(int typeId, String name, double lotUnits, double unitPrice, double unitVolume, long lots,
                        double refiningFee, Map<Integer, Double> materials) {

        double cost() {
            return lotUnits * unitPrice + refiningFee;
        }

        long material(int typeId, long lots) {
            return (long) Math.floor(materials.getOrDefault(typeId, 0.0) * lots + 1e-6);
        }
    }

    public record Purchase(int typeId, String name, long units, double unitPrice, double volume, boolean ore) {

        public double cost() {
            return units * unitPrice;
        }
    }

    public record Plan(List<Purchase> purchases, Map<Integer, Long> leftOver, Map<Integer, Long> missing,
                       double refiningFees, Double directCost, double directVolume) {

        public static final Plan NOTHING = new Plan(List.of(), Map.of(), Map.of(), 0, null, 0);

        public double cost() {
            return purchases.stream().mapToDouble(Purchase::cost).sum() + refiningFees;
        }

        public double volume() {
            return purchases.stream().mapToDouble(Purchase::volume).sum();
        }
    }

    public static Plan plan(Map<Integer, Long> wanted, OreCatalog catalog, Refining refining, Prices prices,
                            boolean buyMaterials) {
        Map<Integer, Long> needs = new TreeMap<>(wanted);
        needs.values().removeIf(amount -> amount <= 0);
        if (needs.isEmpty()) {
            return Plan.NOTHING;
        }
        List<Offer> ores = catalog.ores().values().stream()
                .filter(ore -> OreValues.isWorthShowing(ore) && ore.compressedTypeId() != null
                        && OreFacts.averageMaterials(ore.typeId()).isEmpty()
                        && ore.materials().keySet().stream().anyMatch(needs::containsKey))
                .map(ore -> offer(ore, refining, prices))
                .filter(offer -> offer != null && offer.lots() > 0)
                .sorted(Comparator.comparingInt(Offer::typeId))
                .toList();
        Map<Integer, Offer> direct = new HashMap<>();
        needs.keySet().forEach(typeId -> {
            Offer offer = offer(catalog.materials().get(typeId), prices);
            if (offer != null) {
                direct.put(typeId, offer);
            }
        });
        Map<Integer, Offer> allowed = buyMaterials ? direct : Map.of();
        double scale = Math.max(1, needs.entrySet().stream()
                .mapToDouble(need -> alone(need.getKey(), need.getValue(), ores, allowed)).sum());
        long[] lots = improve(cheapest(needs, ores, allowed, scale), needs, ores, allowed, UNMET_COST * scale);
        return toPlan(needs, ores, withoutTrifles(lots, needs, ores, allowed, UNMET_COST * scale), direct,
                buyMaterials);
    }

    private static long[] withoutTrifles(long[] lots, Map<Integer, Long> needs, List<Offer> ores,
                                         Map<Integer, Offer> direct, double unmetCost) {
        double mostCost = cost(lots, needs, ores, direct, unmetCost) * (1 + FEWER_ORES_COST);
        long[] kept = lots;
        for (int ore : used(lots).sorted(Comparator.comparingDouble(i -> lots[i] * ores.get(i).cost())).toList()) {
            long[] without = kept.clone();
            without[ore] = 0;
            improve(without, needs, ores, direct, unmetCost);
            if (cost(without, needs, ores, direct, unmetCost) <= mostCost) {
                kept = without;
            }
        }
        return kept;
    }

    private static Stream<Integer> used(long[] lots) {
        return IntStream.range(0, lots.length).filter(i -> lots[i] > 0).boxed();
    }

    private static Offer offer(Ore ore, Refining refining, Prices prices) {
        Double price = prices.price(ore.compressedTypeId(), BUYING);
        MarketQuote quote = prices.quotes().get(ore.compressedTypeId());
        if (price == null || quote == null) {
            return null;
        }
        double yield = refining.yieldOf(ore);
        Map<Integer, Double> materials = new HashMap<>();
        double fee = 0;
        for (Map.Entry<Integer, Long> material : ore.materials().entrySet()) {
            double amount = material.getValue() * yield;
            materials.put(material.getKey(), amount);
            Double each = prices.price(material.getKey(), BUYING);
            fee += each == null ? 0 : each * amount * refining.tax();
        }
        return new Offer(ore.compressedTypeId(), "Compressed " + ore.name(), ore.portionSize(), price,
                ore.compressedVolume(), (long) (quote.sellVolume() / ore.portionSize()), fee, materials);
    }

    private static Offer offer(OreMaterial material, Prices prices) {
        Double price = material == null ? null : prices.price(material.typeId(), BUYING);
        return price == null ? null : new Offer(material.typeId(), material.name(), 1, price, material.volume(),
                Long.MAX_VALUE, 0, Map.of(material.typeId(), 1.0));
    }

    private static Plan toPlan(Map<Integer, Long> needs, List<Offer> ores, long[] lots, Map<Integer, Offer> direct,
                               boolean buyMaterials) {
        List<Purchase> purchases = new ArrayList<>();
        Map<Integer, Long> refined = new TreeMap<>();
        double fees = 0;
        for (int i = 0; i < lots.length; i++) {
            if (lots[i] == 0) {
                continue;
            }
            Offer offer = ores.get(i);
            long units = Math.round(lots[i] * offer.lotUnits());
            purchases.add(new Purchase(offer.typeId(), offer.name(), units, offer.unitPrice(),
                    units * offer.unitVolume(), true));
            fees += offer.refiningFee() * lots[i];
            for (int typeId : offer.materials().keySet()) {
                refined.merge(typeId, offer.material(typeId, lots[i]), Long::sum);
            }
        }
        purchases.sort(Comparator.comparingDouble(Purchase::cost).reversed());
        Map<Integer, Long> missing = new TreeMap<>();
        Double directCost = 0.0;
        double directVolume = 0;
        for (Map.Entry<Integer, Long> need : needs.entrySet()) {
            Offer offer = direct.get(need.getKey());
            long lacking = need.getValue() - refined.getOrDefault(need.getKey(), 0L);
            if (offer == null) {
                directCost = null;
            } else {
                directCost = directCost == null ? null : directCost + need.getValue() * offer.unitPrice();
                directVolume += need.getValue() * offer.unitVolume();
            }
            if (lacking > 0 && offer != null && buyMaterials) {
                purchases.add(new Purchase(offer.typeId(), offer.name(), lacking, offer.unitPrice(),
                        lacking * offer.unitVolume(), false));
            } else if (lacking > 0) {
                missing.put(need.getKey(), lacking);
            }
            refined.merge(need.getKey(), -need.getValue(), Long::sum);
        }
        refined.values().removeIf(amount -> amount <= 0);
        return new Plan(purchases, refined, missing, fees, directCost, directVolume);
    }

    private static long[] improve(long[] lots, Map<Integer, Long> needs, List<Offer> ores,
                                  Map<Integer, Offer> direct, double unmetCost) {
        List<Integer> used = used(lots).toList();
        double cost = cost(lots, needs, ores, direct, unmetCost);
        boolean improved = true;
        while (improved) {
            improved = false;
            for (int i : used) {
                for (int step : new int[]{-1, 1}) {
                    long changed = lots[i] + step;
                    if (changed < 0 || changed > ores.get(i).lots()) {
                        continue;
                    }
                    lots[i] = changed;
                    double changedCost = cost(lots, needs, ores, direct, unmetCost);
                    if (changedCost < cost - TINY * Math.abs(cost)) {
                        cost = changedCost;
                        improved = true;
                    } else {
                        lots[i] = changed - step;
                    }
                }
            }
        }
        return lots;
    }

    private static double cost(long[] lots, Map<Integer, Long> needs, List<Offer> ores, Map<Integer, Offer> direct,
                               double unmetCost) {
        double cost = 0;
        for (int i = 0; i < lots.length; i++) {
            cost += lots[i] * ores.get(i).cost();
        }
        for (Map.Entry<Integer, Long> need : needs.entrySet()) {
            long lacking = need.getValue();
            for (int i = 0; i < lots.length; i++) {
                if (lots[i] > 0) {
                    lacking -= ores.get(i).material(need.getKey(), lots[i]);
                }
            }
            if (lacking > 0) {
                Offer offer = direct.get(need.getKey());
                cost += offer != null ? lacking * offer.unitPrice() : unmetCost * lacking / need.getValue();
            }
        }
        return cost;
    }

    private static long[] cheapest(Map<Integer, Long> needs, List<Offer> ores, Map<Integer, Offer> direct,
                                   double scale) {
        List<Integer> materials = List.copyOf(needs.keySet());
        int bought = ores.size();
        int columns = bought + materials.size();
        double[][] rows = new double[materials.size() + bought][columns + 1];
        double[] cost = new double[columns + 1];
        for (int row = 0; row < materials.size(); row++) {
            int typeId = materials.get(row);
            double need = needs.get(typeId);
            rows[row][0] = -1;
            for (int i = 0; i < bought; i++) {
                rows[row][i + 1] = ores.get(i).materials().getOrDefault(typeId, 0.0) / need * scale
                        / ores.get(i).cost();
            }
            Offer offer = direct.get(typeId);
            rows[row][bought + row + 1] = 1;
            cost[bought + row + 1] = offer == null ? UNMET_COST : offer.unitPrice() * need / scale;
        }
        for (int i = 0; i < bought; i++) {
            rows[materials.size() + i][0] = ores.get(i).lots() * ores.get(i).cost() / scale;
            rows[materials.size() + i][i + 1] = -1;
            cost[i + 1] = 1;
        }
        double[] amounts = solve(rows, cost);
        long[] lots = new long[bought];
        for (int i = 0; i < bought; i++) {
            lots[i] = Math.min(ores.get(i).lots(),
                    (long) Math.ceil(amounts[i] * scale / ores.get(i).cost() - 1e-6));
        }
        return lots;
    }

    private static double alone(int typeId, long need, List<Offer> ores, Map<Integer, Offer> direct) {
        Offer offer = direct.get(typeId);
        double cheapest = offer == null ? Double.MAX_VALUE : offer.unitPrice() * need;
        for (Offer ore : ores) {
            double amount = ore.materials().getOrDefault(typeId, 0.0);
            if (amount > 0) {
                cheapest = Math.min(cheapest, need / amount * ore.cost());
            }
        }
        return cheapest == Double.MAX_VALUE ? 0 : cheapest;
    }

    static double[] solve(double[][] rows, double[] cost) {
        int columns = cost.length - 1;
        int[] basic = new int[rows.length];
        int[] free = new int[columns + 1];
        for (int column = 1; column <= columns; column++) {
            free[column] = column;
        }
        for (int row = 0; row < rows.length; row++) {
            basic[row] = columns + 1 + row;
        }
        for (int pivots = 0; pivots < MOST_PIVOTS; pivots++) {
            int leaving = -1;
            for (int row = 0; row < rows.length; row++) {
                if (rows[row][0] < -TINY && (leaving < 0 || rows[row][0] < rows[leaving][0])) {
                    leaving = row;
                }
            }
            if (leaving < 0) {
                break;
            }
            int entering = -1;
            for (int column = 1; column <= columns; column++) {
                double share = rows[leaving][column];
                if (share > TINY && (entering < 0
                        || cost[column] / share < cost[entering] / rows[leaving][entering])) {
                    entering = column;
                }
            }
            if (entering < 0) {
                break;
            }
            pivot(rows, cost, leaving, entering);
            int swapped = basic[leaving];
            basic[leaving] = free[entering];
            free[entering] = swapped;
        }
        double[] amounts = new double[columns];
        for (int row = 0; row < rows.length; row++) {
            if (basic[row] <= columns) {
                amounts[basic[row] - 1] = Math.max(0, rows[row][0]);
            }
        }
        return amounts;
    }

    private static void pivot(double[][] rows, double[] cost, int leaving, int entering) {
        double[] chosen = rows[leaving];
        double by = chosen[entering];
        for (int column = 0; column < chosen.length; column++) {
            chosen[column] = column == entering ? 1 / by : -chosen[column] / by;
        }
        for (int row = 0; row < rows.length; row++) {
            if (row != leaving) {
                substitute(rows[row], chosen, entering);
            }
        }
        substitute(cost, chosen, entering);
    }

    private static void substitute(double[] line, double[] chosen, int entering) {
        double times = line[entering];
        if (times == 0) {
            return;
        }
        for (int column = 0; column < line.length; column++) {
            line[column] = column == entering ? times * chosen[column] : line[column] + times * chosen[column];
        }
    }

    private OreShopping() {
    }
}
