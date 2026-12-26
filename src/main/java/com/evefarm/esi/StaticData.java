package com.evefarm.esi;

import com.evefarm.util.Http;
import com.evefarm.util.Parallel;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public final class StaticData {

    public static final String TYPES = "invTypes.csv";
    public static final String GROUPS = "invGroups.csv";
    public static final String META_TYPES = "invMetaTypes.csv";
    public static final String SYSTEMS = "mapSolarSystems.csv";
    public static final String CONSTELLATIONS = "mapConstellations.csv";
    public static final String REGIONS = "mapRegions.csv";
    public static final String STATIONS = "staStations.csv";
    public static final String CORPORATIONS = "crpNPCCorporations.csv";
    public static final String FACTIONS = "chrFactions.csv";

    static final Duration KEPT = Duration.ofMinutes(30);
    private static final int AT_ONCE = 5;

    private record Kept(Http.Body file, Instant at) {
    }

    private final FuzzworkApi fuzzworkApi;
    private final Clock clock;
    private final Map<String, Object> locks = new ConcurrentHashMap<>();
    private final Map<String, Kept> kept = new ConcurrentHashMap<>();

    public StaticData(FuzzworkApi fuzzworkApi) {
        this(fuzzworkApi, Clock.systemUTC());
    }

    public StaticData(FuzzworkApi fuzzworkApi, Clock clock) {
        this.fuzzworkApi = fuzzworkApi;
        this.clock = clock;
    }

    public Map<String, String> files(String... names) {
        forgetOld();
        Map<String, String> files = new HashMap<>();
        Parallel.byItem(List.of(names), AT_ONCE, this::file).forEach((name, file) -> files.put(name, file.text()));
        CompletableFuture.delayedExecutor(KEPT.toMinutes() + 1, TimeUnit.MINUTES).execute(this::forgetOld);
        return files;
    }

    private Http.Body file(String name) {
        synchronized (locks.computeIfAbsent(name, ignored -> new Object())) {
            Kept known = kept.get(name);
            if (known != null) {
                return known.file();
            }
            Http.Body fresh = fuzzworkApi.fetchStaticData(name);
            kept.put(name, new Kept(fresh, clock.instant()));
            return fresh;
        }
    }

    private void forgetOld() {
        Instant oldest = clock.instant().minus(KEPT);
        kept.values().removeIf(file -> !file.at().isAfter(oldest));
    }
}
