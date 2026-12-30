package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.LocationCacheDao;
import com.evefarm.esi.EsiException;
import com.evefarm.esi.SdeApi;
import com.evefarm.esi.UniverseApi;
import com.evefarm.esi.dto.SdeStationDto;
import com.evefarm.esi.dto.StructureDto;
import com.evefarm.esi.dto.UniverseNameDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class LocationNameCacheServiceTest {

    private static final long PILOT = 2124165849L;
    private static final long ALT = 2124165850L;
    private static final long CITADEL = 1_035_466_617_946L;
    private static final long JITA_4_4 = 60003760L;
    private static final long ASSEMBLY_PLANT = 1531L;
    private static final long KEEPSTAR = 35834L;

    private UniverseApi universe;
    private SdeApi sde;
    private LocationCacheDao cache;
    private LocationNameCacheService service;

    @BeforeEach
    void setUp() {
        universe = mock(UniverseApi.class);
        sde = mock(SdeApi.class);
        cache = mock(LocationCacheDao.class);
        when(cache.findName(anyLong(), anyLong())).thenReturn(Optional.empty());
        service = new LocationNameCacheService(universe, sde, cache);
    }

    @Test
    void itemsInSpaceAreNamedAfterTheirSolarSystem() {
        when(universe.resolveNames(List.of(30000142L)))
                .thenReturn(List.of(new UniverseNameDto(30000142L, "Jita", "solar_system")));

        assertEquals("Jita", service.resolveLocation(30000142L, PILOT, "token"));

        verify(cache).upsert(30000142L, "Jita", "solar_system", 30000142L);
        verifyNoInteractions(sde);
        verify(universe, never()).getStructure(anyLong(), anyString());
    }

    @Test
    void aStationComesFromTheStaticDataWithTheNameEsiGivesIt() {
        when(sde.station(JITA_4_4)).thenReturn(Optional.of(new SdeStationDto(30000142L, ASSEMBLY_PLANT)));
        when(universe.resolveNames(List.of(JITA_4_4)))
                .thenReturn(List.of(new UniverseNameDto(JITA_4_4, "Jita IV - Moon 4", "station")));

        assertEquals("Jita IV - Moon 4", service.resolveLocation(JITA_4_4, PILOT, "token"));

        verify(cache).upsert(JITA_4_4, "Jita IV - Moon 4", "station", 30000142L, ASSEMBLY_PLANT);
    }

    @Test
    void structuresUseTheAuthenticatedStructureEndpoint() {
        when(universe.getStructure(CITADEL, "token")).thenReturn(new StructureDto("Keepstar", 30000142L, KEEPSTAR));

        assertEquals("Keepstar", service.resolveLocation(CITADEL, PILOT, "token"));

        verify(cache).upsert(CITADEL, "Keepstar", "structure", 30000142L, KEEPSTAR);
    }

    @Test
    void assetSafetyNeedsNoLookup() {
        assertEquals("Asset Safety", service.resolveLocation(2004L, PILOT, "token"));

        verify(cache).upsert(2004L, "Asset Safety", "other", null);
        verifyNoInteractions(sde);
        verify(universe, never()).resolveNames(any());
    }

    @Test
    void aPlaceNobodyKnowsIsRememberedInsteadOfRetriedForever() {
        assertEquals("Unknown Location #40009082", service.resolveLocation(40009082L, PILOT, "token"));

        verify(cache).saveUnknown(40009082L, "Unknown Location #40009082");
        verifyNoInteractions(universe);
    }

    @Test
    void aStationOrSystemEsiHasNoNameForIsRememberedToo() {
        when(sde.station(JITA_4_4)).thenReturn(Optional.of(new SdeStationDto(30000142L, ASSEMBLY_PLANT)));
        when(universe.resolveNames(any())).thenThrow(new EsiException(404, "Ensure all IDs are valid"));

        assertEquals("Unknown Location #60003760", service.resolveLocation(JITA_4_4, PILOT, "token"));
        assertEquals("Unknown System #30000142", service.resolveLocation(30000142L, PILOT, "token"));

        verify(cache).saveUnknown(JITA_4_4, "Unknown Location #60003760");
        verify(cache).saveUnknown(30000142L, "Unknown System #30000142");
    }

    @Test
    void aPlaceTooHighForAStationIsLookedForAmongTheStructures() {
        when(universe.getStructure(1_021_348_135L, "token"))
                .thenReturn(new StructureDto("Old Keepstar", 30000142L, KEEPSTAR));

        assertEquals("Old Keepstar", service.resolveLocation(1_021_348_135L, PILOT, "token"));
    }

    @Test
    void aStationIsAskedForAgainWhenTheStaticDataDidntAnswer() {
        when(sde.station(JITA_4_4)).thenThrow(new IllegalStateException("EVE's static data answered HTTP 503"));

        assertEquals("Location #60003760", service.resolveLocation(JITA_4_4, PILOT, "token"));

        verify(cache).findName(JITA_4_4, PILOT);
        verifyNoMoreInteractions(cache);
    }

    @Test
    void aServerErrorIsRetriedLater() {
        when(universe.resolveNames(List.of(30000142L))).thenThrow(new EsiException(502, "bad gateway"));

        assertEquals("Location #30000142", service.resolveLocation(30000142L, PILOT, "token"));

        verify(cache).findName(30000142L, PILOT);
        verifyNoMoreInteractions(cache);
    }

    @Test
    void aStructureOneCharacterMayNotSeeGetsItsNameFromAnother() {
        LocationCacheDao saved = realCache();
        LocationNameCacheService names = new LocationNameCacheService(universe, sde, saved);
        when(universe.getStructure(CITADEL, "outsider"))
                .thenThrow(new EsiException(403, "{\"error\":\"Forbidden\"}"));
        when(universe.getStructure(CITADEL, "docked"))
                .thenReturn(new StructureDto("Keepstar", 30000142L, KEEPSTAR));

        names.resolveLocations(List.of(CITADEL), PILOT, "outsider");
        names.resolveLocations(List.of(CITADEL), PILOT, "outsider");
        assertEquals(Optional.of("Private Structure #" + CITADEL), saved.findName(CITADEL, PILOT));
        verify(universe, times(1)).getStructure(CITADEL, "outsider");

        names.resolveLocations(List.of(CITADEL), ALT, "docked");

        assertEquals(Optional.of("Keepstar"), saved.findName(CITADEL, PILOT));
    }

    @Test
    void aStructureThatIsGoneIsNotAskedAboutWithEveryCharacter() {
        LocationNameCacheService names = new LocationNameCacheService(universe, sde, realCache());
        when(universe.getStructure(anyLong(), anyString()))
                .thenThrow(new EsiException(404, "{\"error\":\"Structure not found\"}"));

        names.resolveLocations(List.of(CITADEL), PILOT, "token");
        names.resolveLocations(List.of(CITADEL), ALT, "other token");

        verify(universe, times(1)).getStructure(anyLong(), anyString());
    }

    private static LocationCacheDao realCache() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        CharacterDao characters = new CharacterDao(database);
        characters.upsert(PILOT, "Malpais Legate", List.of(), "owner");
        characters.upsert(ALT, "Alt One", List.of(), "owner");
        return new LocationCacheDao(database);
    }
}
