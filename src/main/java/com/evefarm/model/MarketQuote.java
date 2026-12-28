package com.evefarm.model;

import java.time.Instant;

public record MarketQuote(
        int typeId,
        Double sellMin,
        Double sellPercentile,
        Double sellMedian,
        Double sellAverage,
        Double buyMax,
        Double buyPercentile,
        Double buyMedian,
        Double buyAverage,
        double sellVolume,
        double buyVolume,
        int sellOrders,
        int buyOrders,
        Instant fetchedAt
) {

    public Double price(PriceMode mode) {
        return switch (mode) {
            case SELL_MIN -> sellMin;
            case SELL_PERCENTILE -> sellPercentile;
            case SELL_MEDIAN -> sellMedian;
            case SELL_AVG, SELL_MAX -> sellAverage;
            case MIDPOINT -> sellMin == null || buyMax == null ? null : (sellMin + buyMax) / 2;
            case BUY_MAX -> buyMax;
            case BUY_PERCENTILE -> buyPercentile;
            case BUY_MEDIAN -> buyMedian;
            case BUY_AVG, BUY_MIN -> buyAverage;
        };
    }

    public int orders(PriceMode mode) {
        return switch (mode) {
            case SELL_MIN, SELL_PERCENTILE, SELL_MEDIAN, SELL_AVG, SELL_MAX -> sellOrders;
            case MIDPOINT -> Math.min(sellOrders, buyOrders);
            case BUY_MAX, BUY_PERCENTILE, BUY_MEDIAN, BUY_AVG, BUY_MIN -> buyOrders;
        };
    }
}
