package com.evefarm.model;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

public enum PlanetType {
    BARREN("Barren", 'B', 2016, 2267, 2268, 2270, 2073, 2288),
    GAS("Gas", 'G', 13, 2267, 2268, 2309, 2310, 2311),
    ICE("Ice", 'I', 12, 2268, 2272, 2073, 2286, 2310),
    LAVA("Lava", 'L', 2015, 2267, 2272, 2306, 2307, 2308),
    OCEANIC("Oceanic", 'O', 2014, 2268, 2073, 2286, 2287, 2288),
    PLASMA("Plasma", 'P', 2063, 2267, 2270, 2272, 2306, 2308),
    STORM("Storm", 'S', 2017, 2267, 2268, 2308, 2309, 2310),
    TEMPERATE("Temperate", 'T', 11, 2268, 2073, 2287, 2288, 2305);

    private final String label;
    private final char letter;
    private final int typeId;
    private final List<Integer> resources;

    PlanetType(String label, char letter, int typeId, int... resources) {
        this.label = label;
        this.letter = letter;
        this.typeId = typeId;
        this.resources = IntStream.of(resources).boxed().toList();
    }

    public int typeId() {
        return typeId;
    }

    public List<Integer> resources() {
        return resources;
    }

    public boolean has(int rawTypeId) {
        return resources.contains(rawTypeId);
    }

    public boolean hostsHighTech() {
        return this == BARREN || this == TEMPERATE;
    }

    public static Optional<PlanetType> ofLetter(char letter) {
        return Arrays.stream(values()).filter(type -> type.letter == letter).findFirst();
    }

    public static Optional<PlanetType> named(String name) {
        return Arrays.stream(values()).filter(type -> type.label.equalsIgnoreCase(name)).findFirst();
    }

    public static List<PlanetType> with(int rawTypeId) {
        return Arrays.stream(values()).filter(type -> type.has(rawTypeId)).toList();
    }

    @Override
    public String toString() {
        return label;
    }
}
