package com.evefarm.model;

public enum CommandCenter {
    LEVEL_0(1_675, 6_000, 0),
    LEVEL_1(7_057, 9_000, 580_000),
    LEVEL_2(12_136, 12_000, 930_000),
    LEVEL_3(17_215, 15_000, 1_200_000),
    LEVEL_4(21_315, 17_000, 1_500_000),
    LEVEL_5(25_415, 19_000, 2_100_000);

    public static final double PRICE = 90_000;

    private final int cpu;
    private final int power;
    private final double upgradeCost;

    CommandCenter(int cpu, int power, double upgradeCost) {
        this.cpu = cpu;
        this.power = power;
        this.upgradeCost = upgradeCost;
    }

    public static CommandCenter level(int level) {
        return values()[Math.clamp(level, 0, values().length - 1)];
    }

    public int level() {
        return ordinal();
    }

    public int cpu() {
        return cpu;
    }

    public int power() {
        return power;
    }

    public double cost() {
        double cost = PRICE;
        for (int level = 1; level <= ordinal(); level++) {
            cost += level(level).upgradeCost;
        }
        return cost;
    }
}
