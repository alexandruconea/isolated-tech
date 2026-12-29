package com.evefarm.service;

final class LinkLoad {

    private static final double CPU = 15;
    private static final double CPU_PER_KM = 0.2;
    private static final double CPU_GROWTH = 1.4;
    private static final double POWER = 10;
    private static final double POWER_PER_KM = 0.15;
    private static final double POWER_GROWTH = 1.2;
    private static final double CAPACITY = 1_250;

    static double cpu(double km, int level) {
        return CPU + CPU_PER_KM * km * Math.pow(level + 1.0, CPU_GROWTH);
    }

    static double power(double km, int level) {
        return POWER + POWER_PER_KM * km * Math.pow(level + 1.0, POWER_GROWTH);
    }

    // m³ an hour
    static double capacity(int level) {
        return Math.scalb(CAPACITY, level);
    }

    private LinkLoad() {
    }
}
