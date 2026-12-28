package com.evefarm.service;

import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreKind;
import com.evefarm.model.OreMaterial;
import com.evefarm.model.PlanetTier;
import com.evefarm.service.PriceListService.Item;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public enum PriceGroup {
    MINERALS("Minerals"),
    ICE_PRODUCTS("Ice products"),
    MOON_MATERIALS("Moon materials"),
    ORE("Ore"),
    ICE("Ice"),
    MOON_ORE("Moon ore"),
    GAS("Gas"),
    PLANETARY("Planetary materials"),
    YOURS("Your list");

    private final String label;

    PriceGroup(String label) {
        this.label = label;
    }

    public static PriceGroup of(int typeId, PriceCatalog catalog) {
        for (PriceGroup group : values()) {
            if (group.items(catalog).stream().anyMatch(item -> item.typeId() == typeId)) {
                return group;
            }
        }
        return YOURS;
    }

    public List<Item> items(PriceCatalog catalog) {
        return switch (this) {
            case MINERALS -> materials(catalog.ores(), OreMaterial.MINERALS);
            case ICE_PRODUCTS -> materials(catalog.ores(), OreMaterial.ICE_PRODUCTS);
            case MOON_MATERIALS -> materials(catalog.ores(), OreMaterial.MOON_MATERIALS);
            case ORE -> ores(catalog.ores(), OreKind.ORE);
            case ICE -> ores(catalog.ores(), OreKind.ICE);
            case MOON_ORE -> ores(catalog.ores(), OreKind.MOON);
            case GAS -> ores(catalog.ores(), OreKind.GAS);
            case PLANETARY -> planetary(catalog.planets());
            case YOURS -> List.of();
        };
    }

    private static List<Item> planetary(PlanetChains planets) {
        return Arrays.stream(PlanetTier.values()).flatMap(tier -> planets.items(tier).stream())
                .map(item -> new Item(item.typeId(), item.name(), item.volume())).toList();
    }

    private static List<Item> materials(OreCatalog catalog, int groupId) {
        return catalog.materials().values().stream().filter(material -> material.groupId() == groupId)
                .sorted(Comparator.comparingInt(OreMaterial::typeId))
                .map(material -> new Item(material.typeId(), material.name(), material.volume()))
                .toList();
    }

    private static List<Item> ores(OreCatalog catalog, OreKind kind) {
        List<Item> items = new ArrayList<>();
        catalog.ores().values().stream().filter(ore -> ore.kind() == kind && OreValues.isWorthShowing(ore))
                .sorted(Comparator.comparing(Ore::name))
                .forEach(ore -> {
                    items.add(new Item(ore.typeId(), ore.name(), ore.volume()));
                    if (ore.compressedTypeId() != null) {
                        items.add(new Item(ore.compressedTypeId(), "Compressed " + ore.name(),
                                ore.compressedVolume()));
                    }
                });
        return items;
    }

    @Override
    public String toString() {
        return label;
    }
}
