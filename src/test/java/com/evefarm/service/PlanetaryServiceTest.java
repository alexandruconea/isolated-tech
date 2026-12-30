package com.evefarm.service;

import com.evefarm.auth.AuthService;
import com.evefarm.auth.OAuthConfig;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.PlanetColonyDao;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.esi.PlanetsApi;
import com.evefarm.model.PlanetColony;
import com.evefarm.model.PlanetPin;
import com.evefarm.model.PlanetRoute;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlanetaryServiceTest {

    private static final long PILOT = 42L;
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private static final String LIST = """
            [{"planet_id": 101, "solar_system_id": 30002537, "planet_type": "barren", "upgrade_level": 4,
              "num_pins": 3, "last_update": "%s", "owner_id": 42}]
            """.formatted(NOW);

    private final AuthService auth = mock(AuthService.class);
    private final EsiHttpClient client = spy(new EsiHttpClient());
    private final CelestialNameService celestials = mock(CelestialNameService.class);
    private final PlanetCatalogService catalog = mock(PlanetCatalogService.class);
    private final PriceService prices = mock(PriceService.class);
    private CharacterDao characters;
    private PlanetaryService service;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        characters = new CharacterDao(database);
        characters.upsert(PILOT, "Pilot", List.of(OAuthConfig.PLANETS_SCOPE), "hash");
        when(auth.getValidAccessToken(PILOT)).thenReturn("token");
        when(catalog.catalog()).thenReturn(PlanetFixtures.catalog());
        esiAnswers("/characters/42/planets/", LIST);
        when(celestials.planet(101)).thenReturn(Optional.of("Uedama IV"));
        extractorExpiring(NOW.plus(3, ChronoUnit.HOURS));
        service = new PlanetaryService(auth, characters, new PlanetsApi(client), celestials,
                new PlanetColonyDao(database), catalog, mock(LocationNameCacheService.class), prices);
    }

    private void esiAnswers(String path, String body) {
        doReturn(body).when(client).get(eq(path), any(), any());
    }

    private void extractorExpiring(Instant expires) {
        esiAnswers("/characters/42/planets/101/",
                PlanetFixtures.extractorLayout(NOW.minus(1, ChronoUnit.DAYS), expires));
    }

    @Test
    void theColoniesAreKeptAsTheyWereReadAndTheirNamesLookedUpOnce() {
        service.refreshColoniesForCharacter(PILOT);
        service.refreshColoniesForCharacter(PILOT);

        List<PlanetColony> colonies = service.colonies();
        assertEquals(1, colonies.size());
        PlanetColony colony = colonies.getFirst();
        assertEquals("Uedama IV", colony.planetName());
        assertEquals("Pilot", colony.characterName());
        assertEquals("barren", colony.planetType());
        assertEquals(4, colony.upgradeLevel());
        assertEquals(NOW, colony.lastUpdate());
        assertEquals(List.of(new PlanetRoute(7, 2, 1, 2268, 90_000), new PlanetRoute(8, 1, 3, 2268, 3000),
                new PlanetRoute(9, 3, 1, 3645, 20)), colony.routes());
        PlanetPin launchpad = colony.pins().getFirst();
        assertEquals(Map.of(3645, 120L, 2268, 600_000L), launchpad.contents());
        assertEquals(new PlanetPin.Program(3600, 2268, 1000, 2), colony.pins().get(1).extractor());
        assertEquals(121, colony.pins().get(2).schematicId());
        verify(celestials, times(1)).planet(101);
        verify(prices, times(2)).ensureFreshPrices(Set.of(2268, 3645));
    }

    @Test
    void aColonyThatIsGoneFromTheGameIsForgotten() {
        service.refreshColoniesForCharacter(PILOT);
        esiAnswers("/characters/42/planets/", "[]");

        service.refreshColoniesForCharacter(PILOT);

        assertEquals(List.of(), service.colonies());
    }

    @Test
    void theColoniesOfARemovedCharacterAreForgotten() {
        service.refreshColoniesForCharacter(PILOT);

        characters.remove(PILOT);
        characters.upsert(PILOT, "Pilot", List.of(OAuthConfig.PLANETS_SCOPE), "hash");

        assertEquals(List.of(), service.colonies());
    }

    @Test
    void aCharacterAddedBeforeIsAskedToBeAddedAgain() {
        characters.upsert(PILOT, "Pilot", List.of(), "hash");

        IllegalStateException refusal = assertThrows(IllegalStateException.class,
                () -> service.refreshColoniesForCharacter(PILOT));

        assertTrue(refusal.getMessage().startsWith("Add Pilot again"), refusal.getMessage());
        assertTrue(refusal.getMessage().contains("read its planetary colonies"), refusal.getMessage());
    }

    @Test
    void whatStopsWithinADayIsAnAlert() {
        service.refreshColoniesForCharacter(PILOT);

        Map<String, String> alerts = service.alerts(PILOT, NOW);

        assertEquals(List.of("Pilot: Uedama IV - Extractor stops in 3h"), List.copyOf(alerts.values()));
        assertEquals(List.of("101:EXTRACTOR_ENDS:0:SOON:" + NOW.plus(3, ChronoUnit.HOURS)),
                List.copyOf(alerts.keySet()));
        assertEquals(List.of("Pilot: Uedama IV - Extractor stopped 2h ago"),
                List.copyOf(service.alerts(PILOT, NOW.plus(5, ChronoUnit.HOURS)).values()));
        assertEquals(Map.of(), service.alerts(PILOT + 1, NOW));
    }

    @Test
    void whatIsFurtherOffIsNotAnAlertYet() {
        extractorExpiring(NOW.plus(3, ChronoUnit.DAYS));
        service.refreshColoniesForCharacter(PILOT);

        assertEquals(Map.of(), service.alerts(PILOT, NOW));
    }
}
