package com.evefarm.service;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetSchematic;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.IntPredicate;

public final class PlanetChains {

    private static final double SECONDS_PER_HOUR = 3_600;

    private final PlanetCatalog catalog;
    private final Map<Integer, PlanetSchematic> recipes = new HashMap<>();
    private final Map<Integer, List<Integer>> uses = new HashMap<>();
    private final Map<PlanetTier, List<PlanetItem>> items = new HashMap<>();

    public PlanetChains(PlanetCatalog catalog) {
        this.catalog = catalog;
        catalog.schematics().values().forEach(schematic -> {
            recipes.put(schematic.outputTypeId(), schematic);
            schematic.inputs().keySet().forEach(input -> uses.computeIfAbsent(input, ignored -> new ArrayList<>())
                    .add(schematic.outputTypeId()));
        });
        catalog.items().values().stream()
                .sorted(Comparator.comparing(PlanetItem::name))
                .forEach(item -> PlanetTier.ofGroup(item.groupId()).ifPresent(tier ->
                        items.computeIfAbsent(tier, ignored -> new ArrayList<>()).add(item)));
    }

    public boolean isEmpty() {
        return catalog.isEmpty();
    }

    public PlanetItem item(int typeId) {
        return catalog.item(typeId);
    }

    public String name(int typeId) {
        return catalog.item(typeId).name();
    }

    public List<PlanetItem> items(PlanetTier tier) {
        return items.getOrDefault(tier, List.of());
    }

    Map<PlanetBuilding, Integer> buildings(PlanetType type) {
        Map<PlanetBuilding, Integer> buildings = new EnumMap<>(PlanetBuilding.class);
        catalog.items().values().stream().filter(item -> item.name().startsWith(type + " ")).forEach(item ->
                item.building().ifPresent(building -> buildings.put(building, item.typeId())));
        return buildings;
    }

    public PlanetTier tier(int typeId) {
        return PlanetTier.ofGroup(catalog.item(typeId).groupId()).orElse(PlanetTier.RAW);
    }

    public PlanetSchematic recipe(int typeId) {
        return recipes.get(typeId);
    }

    public List<Integer> usedIn(int typeId) {
        return uses.getOrDefault(typeId, List.of());
    }

    public Set<Integer> madeFrom(int typeId) {
        return new TreeSet<>(needs(typeId, 1, item -> false).keySet());
    }

    public Set<Integer> raws(int typeId) {
        Set<Integer> raws = new TreeSet<>(madeFrom(typeId));
        raws.removeIf(item -> tier(item) != PlanetTier.RAW);
        return raws;
    }

    public Map<Integer, Double> needs(int typeId, double units, IntPredicate comesReady) {
        Map<Integer, Double> needs = new LinkedHashMap<>();
        add(needs, typeId, units, comesReady);
        return needs;
    }

    private void add(Map<Integer, Double> needs, int typeId, double units, IntPredicate comesReady) {
        needs.merge(typeId, units, Double::sum);
        PlanetSchematic recipe = recipes.get(typeId);
        if (recipe != null && !comesReady.test(typeId)) {
            new TreeMap<>(recipe.inputs()).forEach((input, quantity) ->
                    add(needs, input, units * quantity / recipe.outputQuantity(), comesReady));
        }
    }

    ColonyWork work(int typeId, IntPredicate comesReady) {
        List<ColonyWork.Step> steps = new ArrayList<>();
        Map<Integer, Double> extracted = new LinkedHashMap<>();
        Map<Integer, Double> brought = new LinkedHashMap<>();
        needs(typeId, 1, comesReady).forEach((item, units) -> {
            PlanetSchematic recipe = recipes.get(item);
            if (comesReady.test(item)) {
                brought.put(item, units);
            } else if (recipe == null) {
                extracted.put(item, units);
            } else {
                steps.add(new ColonyWork.Step(item, tier(item),
                        units * recipe.cycleSeconds() / SECONDS_PER_HOUR / recipe.outputQuantity()));
            }
        });
        return new ColonyWork(typeId, List.copyOf(steps), extracted, brought, volume(brought),
                item(typeId).volume());
    }

    private double volume(Map<Integer, Double> units) {
        return units.entrySet().stream().mapToDouble(entry -> entry.getValue() * item(entry.getKey()).volume()).sum();
    }
}
