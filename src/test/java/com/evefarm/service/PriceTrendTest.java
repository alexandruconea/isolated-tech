package com.evefarm.service;

import com.evefarm.model.PriceDay;
import com.evefarm.service.PriceTrend.ForecastPoint;
import com.evefarm.service.PriceTrend.Point;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceTrendTest {

    private static final LocalDate FIRST = LocalDate.of(2026, 12, 1);

    private static List<PriceDay> days(int count, IntToDoubleFunction price) {
        List<PriceDay> days = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double average = price.applyAsDouble(i);
            days.add(new PriceDay(FIRST.plusDays(i), average, average * 1.1, average * 0.9, 100, 10));
        }
        return days;
    }

    @Test
    void aSillyPriceIsLeftOutAndTheRestStays() {
        List<PriceDay> days = days(30, i -> i == 12 ? 5_000 : 4 + i % 3 * 0.1);

        List<PriceDay> kept = PriceTrend.withoutOutliers(days);

        assertEquals(29, kept.size());
        assertTrue(kept.stream().noneMatch(day -> day.average() > 5));
    }

    @Test
    void aSillyHighestPriceDoesNotStretchTheDay() {
        List<PriceDay> days = days(20, i -> 10);
        PriceDay normal = days.get(8);
        days.set(8, new PriceDay(normal.day(), 10, 100_000, 0.01, 100, 10));

        PriceDay cleaned = PriceTrend.withoutOutliers(days).get(8);

        assertEquals(10, cleaned.highest());
        assertEquals(10, cleaned.lowest());
        assertEquals(100, cleaned.volume());
    }

    @Test
    void aPriceThatMovesForGoodIsNotAnOutlier() {
        List<PriceDay> doubled = days(40, i -> i < 20 ? 10 : 20);
        assertEquals(40, PriceTrend.withoutOutliers(doubled).size());
        assertEquals(3, PriceTrend.withoutOutliers(days(3, i -> i == 1 ? 900 : 1)).size(), "too few days to tell");
    }

    @Test
    void averagesStartOnceThereAreEnoughDays() {
        List<Point> averages = PriceTrend.movingAverage(days(7, i -> i + 1), 5);

        assertEquals(List.of(new Point(FIRST.plusDays(4), 3), new Point(FIRST.plusDays(5), 4),
                new Point(FIRST.plusDays(6), 5)), averages);
        assertEquals(List.of(), PriceTrend.movingAverage(days(4, i -> 1), 5));
        assertEquals(5, PriceTrend.averageOf(days(7, i -> i + 1), 5));
        assertEquals(1.5, PriceTrend.averageOf(days(2, i -> i + 1), 5));
        assertNull(PriceTrend.averageOf(List.of(), 5));
    }

    @Test
    void theChangeComparesWithTheLastPriceBeforeThatDay() {
        assertEquals(0.5, PriceTrend.change(days(8, i -> i == 0 ? 10 : 15), 7), 1e-9);
        List<PriceDay> withGap = new ArrayList<>(days(9, i -> i == 0 ? 10 : 20));
        withGap.remove(1);
        assertEquals(1.0, PriceTrend.change(withGap, 7), 1e-9, "the day before the gap counts");
        assertNull(PriceTrend.change(days(5, i -> 10), 7), "no price that long ago");
        assertNull(PriceTrend.change(List.of(), 7));
    }

    @Test
    void theForecastFollowsTheTrendAndSlowsDown() {
        List<ForecastPoint> forecast = PriceTrend.forecast(days(14, i -> 100 + i));

        assertEquals(PriceTrend.FORECAST_DAYS, forecast.size());
        assertEquals(FIRST.plusDays(14), forecast.getFirst().day());
        assertEquals(113.75, forecast.getFirst().value(), 1e-9);
        assertEquals(113.75 + 0.5625, forecast.get(1).value(), 1e-9);
        assertEquals(forecast.getFirst().value(), forecast.getFirst().low(), 1e-9, "a steady trend has no error");
        assertEquals(List.of(), PriceTrend.forecast(days(4, i -> 1)));
        assertEquals(List.of(), PriceTrend.forecast(List.of()));
    }

    @Test
    void anUnsteadyPriceWidensTheForecast() {
        List<ForecastPoint> forecast = PriceTrend.forecast(days(14, i -> i % 2 == 0 ? 90 : 110));

        ForecastPoint first = forecast.getFirst();
        ForecastPoint last = forecast.getLast();
        assertTrue(first.high() - first.low() > 10);
        assertTrue(last.high() - last.low() > 2 * (first.high() - first.low()));
        assertTrue(forecast.stream().allMatch(point -> point.low() >= 0));
    }
}
