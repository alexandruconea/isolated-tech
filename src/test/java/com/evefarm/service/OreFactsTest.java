package com.evefarm.service;

import com.evefarm.model.Ore;
import com.evefarm.model.OreFixture;
import com.evefarm.model.OrePlace;
import com.evefarm.model.OrePlace.Empire;
import com.evefarm.model.OrePlace.Space;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreFactsTest {

    @Test
    void anOreIsFoundWhereItsFamilyIs() {
        List<OrePlace> places = OreFacts.places(OreFixture.VELDSPAR);

        assertTrue(places.stream().anyMatch(place -> place.space() == Space.HIGH));
        assertTrue(places.stream().filter(place -> place.space() == Space.HIGH)
                .allMatch(place -> place.isNear(Empire.CALDARI) && place.isNear(Empire.AMARR)));
        assertEquals(60377, OreFacts.skill(OreFixture.VELDSPAR));
    }

    @Test
    void someVersionsOfAnOreAreFoundOnlyInTheirOwnSites() {
        Ore zeroGrade = OreFixture.ore(92371, "Veldspar 0-Grade", 462, "Veldspar", 0.1, 100, null, null, Map.of());
        List<OrePlace> places = OreFacts.places(zeroGrade);

        assertEquals(List.of(Space.HIGH), places.stream().map(OrePlace::space).distinct().toList());
    }

    @Test
    void theNamesFromBeforeTheChangeAreKnown() {
        assertEquals("Concentrated Veldspar", OreFacts.oldName(17470));
        assertEquals("", OreFacts.oldName(1230));
    }

    @Test
    void anUnknownOreHasNoFacts() {
        Ore unknown = OreFixture.ore(1, "New Ore", 99_999, "New", 1, 100, null, null, Map.of());

        assertEquals(List.of(), OreFacts.places(unknown));
        assertEquals("", OreFacts.note(unknown));
        assertNull(OreFacts.skill(unknown));
        assertEquals(Map.of(), OreFacts.averageMaterials(1));
        assertFalse(OreFacts.isLeftOut(1));
    }
}
