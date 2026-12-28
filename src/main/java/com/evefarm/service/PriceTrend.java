package com.evefarm.service;

import com.evefarm.model.PriceDay;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.ToDoubleFunction;

public final class PriceTrend {

    public static final int SHORT_AVERAGE = 5;
    public static final int LONG_AVERAGE = 20;
    public static final int FORECAST_DAYS = 5;
    private static final int FORECAST_FROM_DAYS = 14;
    private static final double FORECAST_DAMPING = 0.75;
    private static final int NEIGHBORS = 7;
    private static final int FEWEST_NEIGHBORS = 5;
    private static final double OUTLIER_FACTOR = 1.5;
    private static final double OUTLIER_SPREADS = 4;

    public record Point(LocalDate day, double value) {
    }

    public record ForecastPoint(LocalDate day, double value, double low, double high) {
    }

    public static List<PriceDay> since(List<PriceDay> days, LocalDate from) {
        return from == null ? days : days.stream().filter(day -> !day.day().isBefore(from)).toList();
    }

    public static List<PriceDay> withoutOutliers(List<PriceDay> days) {
        List<PriceDay> kept = new ArrayList<>();
        for (int i = 0; i < days.size(); i++) {
            PriceDay day = days.get(i);
            if (isOutlier(days, i, PriceDay::average)) {
                continue;
            }
            kept.add(new PriceDay(day.day(), day.average(),
                    isOutlier(days, i, PriceDay::highest) ? day.average() : day.highest(),
                    isOutlier(days, i, PriceDay::lowest) ? day.average() : day.lowest(), day.volume(), day.orders()));
        }
        return kept;
    }

    private static boolean isOutlier(List<PriceDay> days, int index, ToDoubleFunction<PriceDay> value) {
        double[] around = days.subList(Math.max(0, index - NEIGHBORS), Math.min(days.size(), index + NEIGHBORS + 1))
                .stream().mapToDouble(value).toArray();
        double median = median(around);
        double own = value.applyAsDouble(days.get(index));
        if (around.length < FEWEST_NEIGHBORS || median <= 0) {
            return false;
        }
        double[] distances = new double[around.length];
        for (int i = 0; i < around.length; i++) {
            distances[i] = Math.abs(around[i] - median);
        }
        return (own > median * OUTLIER_FACTOR || own < median / OUTLIER_FACTOR)
                && Math.abs(own - median) > OUTLIER_SPREADS * median(distances);
    }

    static double median(double[] values) {
        if (values.length == 0) {
            return 0;
        }
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        int middle = sorted.length / 2;
        return sorted.length % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
    }

    public static List<Point> movingAverage(List<PriceDay> days, int length) {
        List<Point> averages = new ArrayList<>();
        double sum = 0;
        for (int i = 0; i < days.size(); i++) {
            sum += days.get(i).average();
            if (i >= length) {
                sum -= days.get(i - length).average();
            }
            if (i >= length - 1) {
                averages.add(new Point(days.get(i).day(), sum / length));
            }
        }
        return averages;
    }

    public static Double averageOf(List<PriceDay> days, int length) {
        return days.isEmpty() ? null : days.subList(Math.max(0, days.size() - length), days.size()).stream()
                .mapToDouble(PriceDay::average).average().orElse(0);
    }

    public static Double change(List<PriceDay> days, int length) {
        if (days.isEmpty()) {
            return null;
        }
        PriceDay last = days.getLast();
        LocalDate then = last.day().minusDays(length);
        PriceDay before = null;
        for (PriceDay day : days) {
            if (!day.day().isAfter(then)) {
                before = day;
            }
        }
        return before == null || before.average() <= 0 || before.day().isBefore(then.minusDays(length)) ? null
                : last.average() / before.average() - 1;
    }

    public static List<ForecastPoint> forecast(List<PriceDay> days) {
        if (days.isEmpty()) {
            return List.of();
        }
        LocalDate last = days.getLast().day();
        List<PriceDay> recent = since(days, last.minusDays(FORECAST_FROM_DAYS - 1));
        if (recent.size() < FEWEST_NEIGHBORS) {
            return List.of();
        }
        double weights = 0;
        double meanAge = 0;
        double meanValue = 0;
        for (PriceDay day : recent) {
            double weight = weight(day, last);
            weights += weight;
            meanAge += weight * age(day, last);
            meanValue += weight * day.average();
        }
        meanAge /= weights;
        meanValue /= weights;
        double covariance = 0;
        double variance = 0;
        for (PriceDay day : recent) {
            double weight = weight(day, last);
            covariance += weight * (age(day, last) - meanAge) * (day.average() - meanValue);
            variance += weight * (age(day, last) - meanAge) * (age(day, last) - meanAge);
        }
        double slope = variance == 0 ? 0 : -covariance / variance;
        double start = meanValue + slope * meanAge;
        double error = Math.sqrt(recent.stream().mapToDouble(day -> {
            double miss = day.average() - (start - slope * age(day, last));
            return weight(day, last) * miss * miss;
        }).sum() / weights);

        List<ForecastPoint> forecast = new ArrayList<>();
        double value = start;
        double step = slope;
        for (int ahead = 1; ahead <= FORECAST_DAYS; ahead++) {
            step *= FORECAST_DAMPING;
            value = Math.max(0, value + step);
            double spread = error * Math.sqrt(ahead);
            forecast.add(new ForecastPoint(last.plusDays(ahead), value, Math.max(0, value - spread),
                    value + spread));
        }
        return forecast;
    }

    private static double age(PriceDay day, LocalDate last) {
        return last.toEpochDay() - day.day().toEpochDay();
    }

    private static double weight(PriceDay day, LocalDate last) {
        return FORECAST_FROM_DAYS - age(day, last);
    }

    private PriceTrend() {
    }
}
