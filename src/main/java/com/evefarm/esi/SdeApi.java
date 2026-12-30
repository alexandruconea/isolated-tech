package com.evefarm.esi;

import com.evefarm.esi.dto.SdeAsteroidBeltDto;
import com.evefarm.esi.dto.SdeCategoryDto;
import com.evefarm.esi.dto.SdeDogmaDto;
import com.evefarm.esi.dto.SdeGroupDto;
import com.evefarm.esi.dto.SdePlanetDto;
import com.evefarm.esi.dto.SdeSolarSystemDto;
import com.evefarm.esi.dto.SdeStationDto;
import com.evefarm.esi.dto.SdeTypeDto;
import com.evefarm.util.Http;
import com.evefarm.util.Json;
import com.evefarm.util.WebService;

import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

public final class SdeApi {

    private static final String LATEST = "https://sde.evetech.net/tranquility/latest/";
    private static final Http.Limits LIMITS = new Http.Limits(Duration.ofSeconds(20), Duration.ofMinutes(5), 128);
    private static final String ATTRIBUTES = "typeDogma";
    private static final int ATTEMPTS = 3;
    private static final int NOT_FOUND = 404;
    private static final int TOO_MANY_REQUESTS = 429;
    static final Duration RELEASE_KEPT = Duration.ofMinutes(5);

    private record Release(String folder, Instant until) {
    }

    private final WebService sde = new WebService("EVE's static data", Http.FOLLOWING_REDIRECTS, LIMITS);
    private final String latest;
    private final Clock clock;
    private final EsiLimits.Sleeper sleeper;
    private volatile Release release;
    private volatile boolean answering = true;

    public SdeApi() {
        this(LATEST, Clock.systemUTC(), Thread::sleep);
    }

    SdeApi(String latest, Clock clock, EsiLimits.Sleeper sleeper) {
        this.latest = latest;
        this.clock = clock;
        this.sleeper = sleeper;
    }

    public Optional<SdeTypeDto> type(int typeId) {
        return read("types", typeId, SdeTypeDto.class);
    }

    public Optional<SdeGroupDto> group(int groupId) {
        return read("groups", groupId, SdeGroupDto.class);
    }

    public Optional<SdeCategoryDto> category(int categoryId) {
        return read("categories", categoryId, SdeCategoryDto.class);
    }

    public Optional<SdeStationDto> station(long stationId) {
        return read("npcStations", stationId, SdeStationDto.class);
    }

    public Optional<SdeSolarSystemDto> solarSystem(long solarSystemId) {
        return read("mapSolarSystems", solarSystemId, SdeSolarSystemDto.class);
    }

    public Optional<SdePlanetDto> planet(long planetId) {
        return read("mapPlanets", planetId, SdePlanetDto.class);
    }

    public Optional<SdeAsteroidBeltDto> asteroidBelt(long beltId) {
        return read("mapAsteroidBelts", beltId, SdeAsteroidBeltDto.class);
    }

    public Map<Integer, Double> attributes(int typeId) {
        return read(ATTRIBUTES, typeId, SdeDogmaDto.class).map(SdeDogmaDto::values).orElse(Map.of());
    }

    public Map<Integer, Map<Integer, Double>> attributesOfTypesWith(int attributeId) {
        String all = file(ATTRIBUTES + ".jsonl").orElseThrow(
                () -> new IllegalStateException("EVE's static data has no attributes of items anymore"));
        return all.lines().map(line -> Json.read(line, SdeDogmaDto.class, "the attributes of an item"))
                .filter(type -> type.has(attributeId))
                .collect(Collectors.toMap(SdeDogmaDto::typeId, SdeDogmaDto::values));
    }

    private <T> Optional<T> read(String table, long key, Class<T> type) {
        return file(table + "/" + key + ".json").map(json -> Json.read(json, type, table + " " + key));
    }

    private Optional<String> file(String name) {
        for (int attempt = 1; ; attempt++) {
            Release known = release;
            boolean lookUp = known == null || !clock.instant().isBefore(known.until());
            HttpResponse<Http.Body> response =
                    sde.ask(Http.request((lookUp ? latest : known.folder()) + name).GET());
            boolean found = Http.isGood(response);
            if (found || response.statusCode() == NOT_FOUND) {
                answering = true;
                if (lookUp) {
                    keepFolder(response.uri().toString(), name);
                }
                return found ? Optional.of(response.body().text()) : Optional.empty();
            }
            boolean busy = response.statusCode() == TOO_MANY_REQUESTS || response.statusCode() >= 500;
            if (!busy || !answering || attempt == ATTEMPTS) {
                answering = false;
                return Optional.of(sde.good(response).text());
            }
            rest(Duration.ofSeconds(attempt));
        }
    }

    private void keepFolder(String address, String name) {
        if (address.endsWith(name)) {
            release = new Release(address.substring(0, address.length() - name.length()),
                    clock.instant().plus(RELEASE_KEPT));
        }
    }

    private void rest(Duration time) {
        try {
            sleeper.sleep(time);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for EVE's static data", e);
        }
    }
}
