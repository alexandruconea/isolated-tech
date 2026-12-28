package com.evefarm.service;

import com.evefarm.esi.EsiException;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.dto.MarketOrderDto;
import com.evefarm.model.MarketPlace;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class RegionOrders {

    public static final Duration MAX_AGE = Duration.ofMinutes(5);

    private final MarketsApi marketsApi;
    private final Clock clock;
    private final Map<String, Read> kept = new ConcurrentHashMap<>();

    public record Read(List<MarketOrderDto> orders, Instant at) {
    }

    public RegionOrders(MarketsApi marketsApi) {
        this(marketsApi, Clock.systemUTC());
    }

    RegionOrders(MarketsApi marketsApi, Clock clock) {
        this.marketsApi = marketsApi;
        this.clock = clock;
    }

    public Read read(long regionId, int typeId, boolean again) {
        String key = MarketPlace.regionWhereSold(typeId, regionId) + ":" + typeId;
        Instant now = clock.instant();
        Read read = kept.get(key);
        if (!again && read != null && isFresh(read, now)) {
            return read;
        }
        Read fresh = new Read(ask(regionId, typeId), now);
        kept.values().removeIf(old -> !isFresh(old, now));
        kept.put(key, fresh);
        return fresh;
    }

    private static boolean isFresh(Read read, Instant now) {
        return read.at().plus(MAX_AGE).isAfter(now);
    }

    private List<MarketOrderDto> ask(long regionId, int typeId) {
        try {
            return marketsApi.listRegionOrders(regionId, typeId);
        } catch (EsiException e) {
            if (!e.isNothingThere()) {
                throw e;
            }
            return List.of();
        }
    }
}
