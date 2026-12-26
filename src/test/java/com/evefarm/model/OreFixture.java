package com.evefarm.model;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class OreFixture {

    public static final int TRITANIUM = 34;
    public static final int PYERITE = 35;
    public static final int MEXALLON = 36;
    public static final int ISOGEN = 37;

    public static final Ore VELDSPAR = ore(1230, "Veldspar", 462, "Veldspar", 0.1, 100, 62516, 62568,
            Map.of(TRITANIUM, 400L));
    public static final Ore SCORDITE = ore(1228, "Scordite", 460, "Scordite", 0.15, 100, 62520, 62572,
            Map.of(TRITANIUM, 150L, PYERITE, 110L));
    public static final Ore OMBER = ore(1227, "Omber", 469, "Omber", 0.6, 100, 62532, null,
            Map.of(PYERITE, 90L, ISOGEN, 75L));
    public static final Ore CLEAR_ICICLE = ore(16262, "Clear Icicle", 465, "Ice", 1000, 1, 28434, null,
            Map.of(16272, 69L, 16273, 35L, 16274, 414L, 16275, 1L));
    public static final Ore ZEOLITES = ore(45490, "Zeolites", 1884, "Ubiquitous Moon Asteroids", 10, 100, 62463, null,
            Map.of(PYERITE, 8000L, MEXALLON, 400L, 16634, 65L));
    public static final Ore FULLERITE_C50 = ore(30370, "Fullerite-C50", 711, "Harvestable Cloud", 1, 1, 62399, null,
            Map.of());

    public static Ore ore(int typeId, String name, int groupId, String family, double volume, int portionSize,
                          Integer compressedTypeId, Integer batchTypeId, Map<Integer, Long> materials) {
        return new Ore(typeId, name, groupId, family, volume, portionSize, true, compressedTypeId,
                compressedTypeId == null ? 0 : volume / 100, batchTypeId, batchTypeId == null ? 0 : volume, materials);
    }

    public static OreCatalog catalog(Ore... ores) {
        return new OreCatalog(List.of(ores).stream().collect(Collectors.toMap(Ore::typeId, Function.identity())),
                Map.of(TRITANIUM, new OreMaterial(TRITANIUM, "Tritanium", 0.01, OreMaterial.MINERALS),
                        PYERITE, new OreMaterial(PYERITE, "Pyerite", 0.01, OreMaterial.MINERALS),
                        MEXALLON, new OreMaterial(MEXALLON, "Mexallon", 0.01, OreMaterial.MINERALS),
                        ISOGEN, new OreMaterial(ISOGEN, "Isogen", 0.01, OreMaterial.MINERALS),
                        16272, new OreMaterial(16272, "Heavy Water", 0.4, OreMaterial.ICE_PRODUCTS),
                        16273, new OreMaterial(16273, "Liquid Ozone", 0.4, OreMaterial.ICE_PRODUCTS),
                        16274, new OreMaterial(16274, "Helium Isotopes", 0.03, OreMaterial.ICE_PRODUCTS),
                        16275, new OreMaterial(16275, "Strontium Clathrates", 3, OreMaterial.ICE_PRODUCTS),
                        16634, new OreMaterial(16634, "Atmospheric Gases", 0.05, OreMaterial.MOON_MATERIALS)));
    }

    private OreFixture() {
    }
}
