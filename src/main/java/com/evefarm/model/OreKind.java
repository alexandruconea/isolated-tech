package com.evefarm.model;

public enum OreKind {
    ORE("Ore"),
    ICE("Ice"),
    MOON("Moon Ore"),
    GAS("Gas");

    private final String label;

    OreKind(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
