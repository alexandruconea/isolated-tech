package com.evefarm.model;

public enum PlanetBuilding {
    EXTRACTOR("extractor", "extractors", 400, 2_600, 45_000, 0),
    EXTRACTOR_HEAD("extractor head", "extractor heads", 110, 550, 0, 0),
    BASIC_FACTORY("Basic Industry Facility", "Basic Industry Facilities", 200, 800, 75_000, 0),
    ADVANCED_FACTORY("Advanced Industry Facility", "Advanced Industry Facilities", 500, 700, 250_000, 0),
    HIGH_TECH_FACTORY("High-Tech Production Plant", "High-Tech Production Plants", 1_100, 400, 525_000, 0),
    STORAGE("Storage Facility", "Storage Facilities", 500, 700, 250_000, 12_000),
    LAUNCHPAD("Launchpad", "Launchpads", 3_600, 700, 900_000, 10_000);

    private final String one;
    private final String many;
    private final int cpu;
    private final int power;
    private final double cost;
    private final double capacity;

    PlanetBuilding(String one, String many, int cpu, int power, double cost, double capacity) {
        this.one = one;
        this.many = many;
        this.cpu = cpu;
        this.power = power;
        this.cost = cost;
        this.capacity = capacity;
    }

    public int cpu() {
        return cpu;
    }

    public int power() {
        return power;
    }

    public double cost() {
        return cost;
    }

    public double capacity() {
        return capacity;
    }

    public String title() {
        return Character.toUpperCase(one.charAt(0)) + one.substring(1);
    }

    public String counted(int count) {
        return count + " " + (count == 1 ? one : many);
    }
}
