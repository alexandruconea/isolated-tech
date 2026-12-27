package com.evefarm.service;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.TradeHub;
import com.evefarm.util.Bundled;
import com.evefarm.util.Json;
import com.fasterxml.jackson.core.type.TypeReference;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

public final class MarketPlaces {

    private static final String RESOURCE = "/market/regions.json";
    private static final List<MarketPlace> HUBS = Arrays.stream(TradeHub.values()).map(MarketPlace::of).toList();
    private static final List<MarketPlace> REGIONS = loadRegions();
    private static final List<MarketPlace> ALL = Stream.concat(HUBS.stream(), REGIONS.stream()).toList();

    public static List<MarketPlace> hubs() {
        return HUBS;
    }

    public static List<MarketPlace> regions() {
        return REGIONS;
    }

    public static List<MarketPlace> all() {
        return ALL;
    }

    public static MarketPlace regionOf(MarketPlace place) {
        return REGIONS.stream().filter(region -> region.id() == place.regionId()).findFirst().orElseThrow();
    }

    public static Optional<MarketPlace> byId(String id) {
        return ALL.stream().filter(place -> String.valueOf(place.id()).equals(id)).findFirst();
    }

    private static List<MarketPlace> loadRegions() {
        Map<Long, String> names = Json.read(Bundled.text(RESOURCE), new TypeReference<Map<Long, String>>() {
        }, "the list of regions");
        return names.entrySet().stream()
                .map(region -> MarketPlace.region(region.getKey(), region.getValue()))
                .sorted(Comparator.comparing(MarketPlace::name))
                .toList();
    }

    private MarketPlaces() {
    }
}
