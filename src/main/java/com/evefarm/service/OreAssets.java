package com.evefarm.service;

import com.evefarm.model.AssetRow;
import com.evefarm.model.OreCatalog;
import com.evefarm.service.OrePile.Stack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class OreAssets {

    public record Place(String name, List<Stack> stacks) {

        public double volume() {
            return stacks.stream().mapToDouble(Stack::volume).sum();
        }
    }

    public static List<Place> of(Collection<AssetRow> assets, OreCatalog catalog) {
        Map<Integer, Stack> known = OrePile.oneOfEach(catalog);
        Map<String, Map<Integer, Stack>> places = new LinkedHashMap<>();
        for (AssetRow asset : assets) {
            Stack one = known.get(asset.typeId());
            if (one != null && asset.quantity() > 0) {
                places.computeIfAbsent(asset.place().name(), name -> new LinkedHashMap<>())
                        .merge(asset.typeId(), new Stack(one.ore(), one.form(), asset.quantity()), OreAssets::together);
            }
        }
        return places.entrySet().stream()
                .map(place -> new Place(place.getKey(), sorted(place.getValue().values())))
                .sorted(Comparator.comparingDouble(Place::volume).reversed())
                .toList();
    }

    public static Place everything(Collection<Place> places) {
        Map<Integer, Stack> stacks = new LinkedHashMap<>();
        places.forEach(place -> place.stacks().forEach(stack ->
                stacks.merge(stack.typeId(), stack, OreAssets::together)));
        return new Place("Everything you have", sorted(stacks.values()));
    }

    private static Stack together(Stack a, Stack b) {
        return new Stack(a.ore(), a.form(), a.units() + b.units());
    }

    private static List<Stack> sorted(Collection<Stack> stacks) {
        List<Stack> sorted = new ArrayList<>(stacks);
        sorted.sort(Comparator.comparingDouble(Stack::volume).reversed().thenComparing(Stack::name));
        return List.copyOf(sorted);
    }

    private OreAssets() {
    }
}
