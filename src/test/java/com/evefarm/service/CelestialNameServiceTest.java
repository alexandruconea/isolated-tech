package com.evefarm.service;

import com.evefarm.esi.SdeApi;
import com.evefarm.esi.dto.SdeAsteroidBeltDto;
import com.evefarm.esi.dto.SdePlanetDto;
import com.evefarm.esi.dto.SdeSolarSystemDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CelestialNameServiceTest {

    private static final long NEW_CALDARI = 30_000_145L;
    private static final long FIRST = 40_009_194L;
    private static final long PRIME = 40_009_198L;
    private static final long OUTERMOST = 40_009_220L;

    private final SdeApi sde = mock(SdeApi.class);
    private final CelestialNameService names = new CelestialNameService(sde);

    @BeforeEach
    void newCaldari() {
        when(sde.solarSystem(NEW_CALDARI)).thenReturn(Optional.of(
                new SdeSolarSystemDto("New Caldari", List.of(FIRST, PRIME, OUTERMOST, 1L))));
        planet(FIRST, 1, "New Caldari I (Matigu)", List.of(11L));
        planet(PRIME, 4, "New Caldari Prime", null);
        planet(OUTERMOST, 14, null, List.of(12L, 13L, 14L));
        when(sde.asteroidBelt(11)).thenReturn(Optional.of(new SdeAsteroidBeltDto(1, null)));
        when(sde.asteroidBelt(12)).thenReturn(Optional.of(new SdeAsteroidBeltDto(1, null)));
        when(sde.asteroidBelt(13)).thenReturn(Optional.of(new SdeAsteroidBeltDto(2, "The Old Belt")));
    }

    private void planet(long planetId, int number, String ownName, List<Long> belts) {
        when(sde.planet(planetId)).thenReturn(Optional.of(new SdePlanetDto(NEW_CALDARI, number, ownName, belts)));
    }

    @Test
    void aPlanetIsNamedAfterItsSystemAndPlace() {
        assertEquals(Optional.of("New Caldari XIV"), names.planet(OUTERMOST));
    }

    @Test
    void aFamousPlanetKeepsItsOwnName() {
        assertEquals(Optional.of("New Caldari Prime"), names.planet(PRIME));
    }

    @Test
    void aPlanetNobodyKnowsHasNoName() {
        assertEquals(Optional.empty(), names.planet(1));
    }

    @Test
    void theBeltsAreNamedAfterTheirPlanets() {
        assertEquals(Map.of(11L, "New Caldari I (Matigu) - Asteroid Belt 1", 12L, "New Caldari XIV - Asteroid Belt 1",
                13L, "The Old Belt"), names.asteroidBelts(NEW_CALDARI));
    }

    @Test
    void aSystemWithoutPlanetsHasNoBelts() {
        when(sde.solarSystem(5)).thenReturn(Optional.of(new SdeSolarSystemDto("J000", null)));

        assertEquals(Map.of(), names.asteroidBelts(5));
        assertEquals(Map.of(), names.asteroidBelts(6));
    }
}
