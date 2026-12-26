package com.evefarm.model;

import java.util.Set;

public enum MarketPrice {
    TRADED("Traded Average", null),
    SELL_MIN(PriceMode.SELL_MIN),
    SELL_PERCENTILE(PriceMode.SELL_PERCENTILE),
    SELL_MEDIAN(PriceMode.SELL_MEDIAN),
    SELL_AVG(PriceMode.SELL_AVG),
    MIDPOINT(PriceMode.MIDPOINT),
    BUY_MAX(PriceMode.BUY_MAX),
    BUY_PERCENTILE(PriceMode.BUY_PERCENTILE),
    BUY_MEDIAN(PriceMode.BUY_MEDIAN),
    BUY_AVG(PriceMode.BUY_AVG);

    private static final Set<MarketPrice> BUY = Set.of(BUY_MAX, BUY_PERCENTILE, BUY_MEDIAN, BUY_AVG);

    private final String label;
    private final PriceMode mode;

    MarketPrice(PriceMode mode) {
        this(mode.toString(), mode);
    }

    MarketPrice(String label, PriceMode mode) {
        this.label = label;
        this.mode = mode;
    }

    public PriceMode mode() {
        return mode;
    }

    public boolean isBuy() {
        return BUY.contains(this);
    }

    @Override
    public String toString() {
        return label;
    }
}
