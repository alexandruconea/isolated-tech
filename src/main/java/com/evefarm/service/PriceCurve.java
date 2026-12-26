package com.evefarm.service;

import com.evefarm.model.PriceDay;
import com.evefarm.service.PriceTrend.ForecastPoint;
import com.evefarm.service.PriceTrend.Point;

import java.util.List;

public record PriceCurve(List<PriceDay> days, List<Point> shortAverage, List<Point> longAverage,
                         List<ForecastPoint> forecast) {

    public static final PriceCurve NONE = new PriceCurve(List.of(), List.of(), List.of(), List.of());

    public static PriceCurve of(List<PriceDay> history, boolean withoutOutliers) {
        List<PriceDay> usual = PriceTrend.withoutOutliers(history);
        List<PriceDay> days = withoutOutliers ? usual : history;
        return new PriceCurve(days, PriceTrend.movingAverage(days, PriceTrend.SHORT_AVERAGE),
                PriceTrend.movingAverage(days, PriceTrend.LONG_AVERAGE), PriceTrend.forecast(usual));
    }

    public boolean isEmpty() {
        return days.isEmpty();
    }
}
