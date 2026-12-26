package com.evefarm.service;

import com.evefarm.model.MarketPrice;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.OrePile.Form;
import com.evefarm.service.OrePile.Stack;
import com.evefarm.service.OreValues.Sale;
import com.evefarm.service.OreValues.Way;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public record RefiningPlan(List<Line> lines, Map<Integer, Long> materials, Sale refineAll, Sale sellAll, Sale best) {

    public static final RefiningPlan NOTHING =
            new RefiningPlan(List.of(), Map.of(), Sale.NONE, Sale.NONE, Sale.NONE);

    public record Line(Stack stack, double refiningYield, long leftOver, Map<Integer, Long> materials,
                       Sale refined, Sale asItIs, Sale compressed, Way way, Double best) {

        public boolean refines() {
            return way == Way.REFINE;
        }
    }

    public static RefiningPlan of(OrePile pile, OreCatalog catalog, Refining refining, Prices prices,
                                  MarketPrice price, double fees, boolean onlyWorthIt) {
        List<Line> lines = new ArrayList<>();
        Map<Integer, Long> materials = new TreeMap<>(pile.materials());
        Sale own = OreValues.refined(pile.materials(), catalog, prices, price).less(fees);
        List<Sale> refined = new ArrayList<>(List.of(own));
        List<Sale> sold = new ArrayList<>(List.of(own));
        List<Sale> best = new ArrayList<>(List.of(own));
        for (Stack stack : pile.stacks()) {
            Line line = line(stack, catalog, refining, prices, price, fees);
            lines.add(line);
            if (line.refines() || !onlyWorthIt) {
                line.materials().forEach((typeId, quantity) -> materials.merge(typeId, quantity, Long::sum));
            }
            refined.add(line.refined());
            sold.add(line.asItIs());
            best.add(new Sale(line.best(), null));
        }
        return new RefiningPlan(lines, materials, OreValues.total(refined), OreValues.total(sold),
                OreValues.total(best));
    }

    private static Line line(Stack stack, OreCatalog catalog, Refining refining, Prices prices, MarketPrice price,
                             double fees) {
        Ore ore = stack.ore();
        Map<Integer, Long> materials = refining.refine(ore, stack.rawUnits());
        Sale refined = OreValues.refined(materials, catalog, prices, price).less(refining.tax()).less(fees);
        Sale asItIs = OreValues.sale(stack.typeId(), stack.units(), prices, price).less(fees);
        Sale compressed = stack.form() != Form.RAW ? Sale.NONE
                : OreValues.sale(ore.compressedTypeId(), stack.units(), prices, price).less(fees);

        Way way = null;
        Double best = null;
        if (refined.counts()) {
            way = Way.REFINE;
            best = refined.value();
        }
        if (asItIs.counts() && (best == null || asItIs.value() > best)) {
            way = stack.form() == Form.RAW ? Way.RAW : Way.COMPRESSED;
            best = asItIs.value();
        }
        if (compressed.counts() && (best == null || compressed.value() > best)) {
            way = Way.COMPRESSED;
            best = compressed.value();
        }
        return new Line(stack, refining.yieldOf(ore), stack.rawUnits() % ore.portionSize(), materials, refined,
                asItIs, compressed, way, best);
    }
}
