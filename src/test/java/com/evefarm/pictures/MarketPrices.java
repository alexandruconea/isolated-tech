package com.evefarm.pictures;

import com.evefarm.model.MarketPlace;
import com.evefarm.util.CsvTable;
import com.evefarm.util.Json;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public final class MarketPrices {

    private static final String THE_FORGE = PublicFiles.ESI + "/markets/10000002/history/?type_id=";
    private static final int GROUP_OF_MINERALS = 18;
    private static final int GILA = 17_715;
    private static final int DAYS = 400;

    private record Day(LocalDate date, double average, double highest, double lowest, long volume, long orders) {

        private Map<String, Object> asInEve() {
            return Map.of("date", date.toString(), "average", rounded(average), "highest", rounded(highest),
                    "lowest", rounded(lowest), "volume", volume, "order_count", orders);
        }
    }

    private final PublicFiles files;
    private final Map<Integer, Double> averages = new HashMap<>();
    private final Set<Integer> withRealHistory = new HashSet<>(Set.of(GILA));

    public MarketPrices(PublicFiles files) {
        this.files = files;
        for (JsonNode price : files.json(PublicFiles.ESI + "/markets/prices/")) {
            averages.put(price.path("type_id").asInt(),
                    price.path("average_price").asDouble(price.path("adjusted_price").asDouble()));
        }
        CsvTable types = files.csv("invTypes.csv");
        types.rows().stream()
                .filter(type -> Integer.valueOf(GROUP_OF_MINERALS).equals(types.integer(type, "groupID"))
                        && types.integer(type, "marketGroupID") != null)
                .forEach(type -> withRealHistory.add(types.integer(type, "typeID")));
        withRealHistory.removeIf(type -> realDays(type).isEmpty());
        withRealHistory.forEach(type -> averages.put(type, realDays(type).getLast().average()));
    }

    public Set<Integer> known() {
        return averages.keySet();
    }

    public double of(int type) {
        return rounded(averages.getOrDefault(type, 0.0));
    }

    public double toBuyers(int type) {
        return of(type) * (0.97 - new Random(type * 17L).nextDouble() * 0.12);
    }

    public long onSale(int type) {
        return Math.round(3 + 4e8 / Math.pow(Math.max(1, of(type)), 1.25) * (0.4 + new Random(type * 7L).nextDouble()));
    }

    public long soldPerDay(int type) {
        return Math.round(1 + 3e9 / Math.pow(Math.max(1, of(type)), 0.95)
                * (0.3 + new Random(type * 5L).nextDouble() * 1.4));
    }

    static double rounded(double isk) {
        return Math.round(isk * 100) / 100.0;
    }

    String offers(Map<String, String> asked) {
        long place = Long.parseLong(asked.getOrDefault("station", asked.getOrDefault("region", "0")));
        Map<String, Object> offers = new LinkedHashMap<>();
        for (String type : asked.get("types").split(",")) {
            int id = Integer.parseInt(type);
            double sell = of(id) * differenceAt(place, id);
            double buy = toBuyers(id) * differenceAt(place, id);
            offers.put(type, Map.of(
                    "sell", offers(id, sell, sell, sell * 1.01, sell * 1.08, sell * 1.2, sell * 3),
                    "buy", offers(id, buy, buy * 0.1, buy * 0.99, buy * 0.95, buy * 0.9, buy)));
        }
        return Json.write(offers);
    }

    private Map<String, Object> offers(int type, double best, double lowest, double percentile, double median,
                                       double average, double highest) {
        return Map.of("weightedAverage", rounded(average), "max", rounded(highest), "min", rounded(lowest),
                "stddev", 1, "median", rounded(median), "volume", best == 0 ? 0 : onSale(type), "orderCount", 60,
                "percentile", rounded(percentile));
    }

    private static double differenceAt(long place, int type) {
        boolean jita = place == MarketPlace.JITA.id() || place == MarketPlace.JITA.regionId();
        return jita ? 1 : 1.03 + new Random(type * 7L + place).nextGaussian() * 0.035;
    }

    String history(long region, int type) {
        List<Day> days = region == MarketPlace.JITA.regionId() && withRealHistory.contains(type) ? realDays(type)
                : madeUpDays(region, type);
        return Json.write(days.stream().map(Day::asInEve).toList());
    }

    private List<Day> realDays(int type) {
        List<Day> days = new ArrayList<>();
        for (JsonNode day : files.json(THE_FORGE + type)) {
            days.add(new Day(LocalDate.parse(day.path("date").asText()), day.path("average").asDouble(),
                    day.path("highest").asDouble(), day.path("lowest").asDouble(), day.path("volume").asLong(),
                    day.path("order_count").asLong()));
        }
        return days;
    }

    private List<Day> madeUpDays(long region, int type) {
        LinkedList<Day> days = new LinkedList<>();
        double price = of(type);
        Random random = new Random(type * 131L + region * 7);
        double calm = 0.004 + random.nextDouble() * 0.014;
        double busy = soldPerDay(type) * (region == MarketPlace.JITA.regionId() ? 1 : 0.1);
        double average = price;
        double pull = 0;
        LocalDate date = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        for (int i = 0; i < DAYS && price > 0; i++, date = date.minusDays(1)) {
            double weekend = date.getDayOfWeek().compareTo(DayOfWeek.FRIDAY) > 0 ? 1.35 : 1;
            double spread = 0.01 + Math.abs(random.nextGaussian()) * 0.02;
            days.addFirst(new Day(date, average, average * (1 + spread), average * (1 - spread),
                    Math.max(1, Math.round(busy * weekend * Math.exp(random.nextGaussian() * 0.35))),
                    Math.round(60 * weekend * (0.6 + random.nextDouble()))));
            pull = pull * 0.9 + random.nextGaussian() * calm * 0.5;
            average *= Math.exp(-pull - random.nextGaussian() * calm * 0.6);
            average += (price - average) * 0.01;
        }
        return days;
    }
}
