package com.evefarm.esi;

import com.evefarm.esi.dto.SdeAsteroidBeltDto;
import com.evefarm.esi.dto.SdeCategoryDto;
import com.evefarm.esi.dto.SdeGroupDto;
import com.evefarm.esi.dto.SdePlanetDto;
import com.evefarm.esi.dto.SdeSolarSystemDto;
import com.evefarm.esi.dto.SdeStationDto;
import com.evefarm.esi.dto.SdeTypeDto;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Timeout(30)
class SdeApiTest {

    private static final Instant NOW = Instant.parse("2026-12-29T20:00:00Z");
    private static final String DECEMBER = "/tranquility/20261217T111834Z/";
    private static final String JANUARY = "/tranquility/20270112T112000Z/";
    private static final String LATEST = "/tranquility/latest/";
    private static final String RIFTER = """
            {"typeID": 587, "basePrice": 0, "description": {"de": "Die Rifter", "en": "The Rifter is a frigate",
             "zh": "x"}, "groupID": 25, "mass": 1067000, "name": {"de": "Rifter (de)", "en": "Rifter"},
             "published": true, "volume": 27289}""";

    private final Map<String, String> files = new ConcurrentHashMap<>();
    private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private final Deque<Integer> refusals = new ArrayDeque<>();
    private final List<Duration> waits = new ArrayList<>();
    private final Clock clock = mock(Clock.class);
    private volatile String release = DECEMBER;
    private HttpServer server;
    private SdeApi sde;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            asked.add(path);
            String file = files.get(path);
            byte[] text = (file == null ? "{\"error\":\"Not found\"}" : file).getBytes(StandardCharsets.UTF_8);
            int status = file == null ? 404 : 200;
            if (!refusals.isEmpty()) {
                status = refusals.removeFirst();
            } else if (path.startsWith(LATEST) && release != null) {
                exchange.getResponseHeaders().add("Location", release + path.substring(LATEST.length()));
                status = 302;
            }
            exchange.sendResponseHeaders(status, text.length);
            exchange.getResponseBody().write(text);
            exchange.close();
        });
        server.start();
        when(clock.instant()).thenReturn(NOW);
        sde = open(waits::add);
    }

    private SdeApi open(EsiLimits.Sleeper sleeper) {
        return new SdeApi("http://127.0.0.1:" + server.getAddress().getPort() + LATEST, clock, sleeper);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private void has(String file, String json) {
        files.put(DECEMBER + file, json);
    }

    @Test
    void anItemIsReadInEnglish() {
        has("types/587.json", RIFTER);
        has("groups/25.json", """
                {"groupID": 25, "categoryID": 6, "name": {"en": "Frigate", "fr": "Frégate"}, "published": true}""");
        has("categories/6.json", """
                {"categoryID": 6, "name": {"en": "Ship", "fr": "Vaisseau"}, "published": true}""");

        assertEquals(Optional.of(new SdeTypeDto(587, "Rifter", "The Rifter is a frigate", 25, true, 27289)),
                sde.type(587));
        assertEquals(Optional.of(new SdeGroupDto(25, "Frigate", 6, true)), sde.group(25));
        assertEquals(Optional.of(new SdeCategoryDto(6, "Ship")), sde.category(6));
    }

    @Test
    void anItemWithoutDescriptionAndVolumeIsReadToo() {
        has("types/2451.json", """
                {"typeID": 2451, "groupID": 1041, "name": {"en": "Old thing"}, "published": false}""");

        assertEquals(Optional.of(new SdeTypeDto(2451, "Old thing", null, 1041, false, 0)), sde.type(2451));
    }

    @Test
    void aNameIsNeverReadAsHtml() {
        has("groups/1.json", """
                {"groupID": 1, "categoryID": 0, "name": {"en": "<html><b>#System"}, "published": false}""");

        assertEquals(" <html><b>#System", sde.group(1).orElseThrow().name());
    }

    @Test
    void thePlacesOfASystemAreRead() {
        has("npcStations/60003760.json", """
                {"stationID": 60003760, "ownerID": 1000035, "solarSystemID": 30000142, "typeID": 52678}""");
        has("mapSolarSystems/30000142.json", """
                {"solarSystemID": 30000142, "name": {"en": "Jita"}, "planetIDs": [40009077, 40009078]}""");
        has("mapPlanets/40009077.json", """
                {"planetID": 40009077, "celestialIndex": 1, "solarSystemID": 30000142, "typeID": 2016}""");
        has("mapPlanets/40139389.json", """
                {"planetID": 40139389, "asteroidBeltIDs": [40139390], "celestialIndex": 3,
                 "solarSystemID": 30002187, "uniqueName": {"en": "Amarr Prime"}}""");
        has("mapAsteroidBelts/40139390.json", """
                {"asteroidBeltID": 40139390, "orbitID": 40139389, "orbitIndex": 2,
                 "uniqueName": {"en": "Amarr Prime - Asteroid Belt 2"}}""");

        assertEquals(Optional.of(new SdeStationDto(30000142, 52678L)), sde.station(60003760));
        assertEquals(Optional.of(new SdeSolarSystemDto("Jita", List.of(40009077L, 40009078L))),
                sde.solarSystem(30000142));
        assertEquals(Optional.of(new SdePlanetDto(30000142, 1, null, null)), sde.planet(40009077));
        assertEquals(Optional.of(new SdePlanetDto(30002187, 3, "Amarr Prime", List.of(40139390L))),
                sde.planet(40139389));
        assertEquals(Optional.of(new SdeAsteroidBeltDto(2, "Amarr Prime - Asteroid Belt 2")),
                sde.asteroidBelt(40139390));
    }

    @Test
    void theAttributesOfAnItemAreReadAndThoseOfAllItemsWithOneAreFound() {
        String implant = """
                {"typeID": 9941, "dogmaAttributes": [{"attributeID": 177, "value": 3},
                 {"attributeID": 331, "value": 2}]}""".replace("\n", "");
        has("typeDogma/9941.json", implant);
        has("typeDogma.jsonl", implant + "\n{\"typeID\": 587, \"dogmaAttributes\": [{\"attributeID\": 9, \"value\": "
                + "350.5}]}\n{\"typeID\": 588, \"dogmaEffects\": []}\n");

        assertEquals(Map.of(177, 3.0, 331, 2.0), sde.attributes(9941));
        assertEquals(Map.of(), sde.attributes(34), "Tritanium has none");
        assertEquals(Map.of(9941, Map.of(177, 3.0, 331, 2.0)), sde.attributesOfTypesWith(331));
        assertEquals(Map.of(587, Map.of(9, 350.5)), sde.attributesOfTypesWith(9));
        assertEquals(Map.of(), sde.attributesOfTypesWith(275));
    }

    @Test
    void withoutTheListOfAttributesNothingIsTakenForAnEmptyList() {
        assertEquals("EVE's static data has no attributes of items anymore", assertThrows(IllegalStateException.class,
                () -> sde.attributesOfTypesWith(275)).getMessage());
    }

    @Test
    void theReleaseIsLookedUpOnceAndAgainAfterFiveMinutes() {
        has("types/587.json", RIFTER);
        files.put(JANUARY + "types/587.json", RIFTER.replace("27289", "28000"));

        assertEquals(Optional.empty(), sde.type(999));
        sde.type(587);
        sde.type(587);

        assertEquals(List.of(LATEST + "types/999.json", DECEMBER + "types/999.json", DECEMBER + "types/587.json",
                DECEMBER + "types/587.json"), asked);

        release = JANUARY;
        when(clock.instant()).thenReturn(NOW.plus(SdeApi.RELEASE_KEPT).minusMillis(1));
        assertEquals(27289, sde.type(587).orElseThrow().volume());
        when(clock.instant()).thenReturn(NOW.plus(SdeApi.RELEASE_KEPT));
        assertEquals(28000, sde.type(587).orElseThrow().volume());
    }

    @Test
    void theNewestFilesAreAlsoReadWhenTheyDontLeadElsewhere() {
        release = null;
        files.put(LATEST + "types/587.json", RIFTER);

        assertEquals("Rifter", sde.type(587).orElseThrow().name());
        assertEquals("Rifter", sde.type(587).orElseThrow().name());
        assertEquals(List.of(LATEST + "types/587.json", LATEST + "types/587.json"), asked);
    }

    @Test
    void aBusyServerIsAskedAgain() {
        has("types/587.json", RIFTER);
        refusals.addAll(List.of(503, 429));

        assertEquals("Rifter", sde.type(587).orElseThrow().name());

        assertEquals(List.of(Duration.ofSeconds(1), Duration.ofSeconds(2)), waits);
    }

    @Test
    void aServerThatIsDownIsWaitedForOnlyOnce() {
        refusals.addAll(List.of(503, 503, 503, 503));

        assertEquals("EVE's static data answered HTTP 503: Not found",
                assertThrows(IllegalStateException.class, () -> sde.type(587)).getMessage());
        assertThrows(IllegalStateException.class, () -> sde.type(588));
        assertEquals(4, asked.size());
        assertEquals(2, waits.size());

        sde.type(587);
        refusals.add(503);
        sde.type(587);
        assertEquals(3, waits.size(), "it answers again, so it is worth waiting for");
    }

    @Test
    void aRefusalIsNotRepeated() {
        refusals.add(403);

        assertThrows(IllegalStateException.class, () -> sde.type(587));

        assertEquals(1, asked.size());
        assertEquals(List.of(), waits);
    }

    @Test
    void whoeverIsStoppedWhileWaitingDoesNotAskAgain() {
        refusals.add(503);
        SdeApi impatient = open(time -> {
            throw new InterruptedException();
        });

        assertThrows(IllegalStateException.class, () -> impatient.type(587));

        assertTrue(Thread.interrupted());
        assertEquals(1, asked.size());
    }

    @Test
    void aNameWithoutEnglishIsMissing() {
        has("groups/2.json", "{\"groupID\": 2, \"categoryID\": 0, \"name\": {\"de\": \"Ding\"}}");

        assertNull(sde.group(2).orElseThrow().name());
    }
}
