package com.evefarm.service;

import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.model.PlanetTemplate.Route;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static com.evefarm.service.PlanetTemplateFixtures.WATER;
import static com.evefarm.service.PlanetTemplateFixtures.template;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetTemplateFormatTest {

    @Test
    void theBuildingsOfAFileAreCountedFromOneAndOursFromZero() {
        PlanetTemplate water = template(WATER);

        assertEquals("Water for two", water.comment());
        assertEquals(5, water.commandCenterLevel());
        assertEquals(new Building(2848, 1.6, 0, 10, 2268), water.buildings().getFirst());
        assertEquals(new Building(2544, 1.636, 0.012, 0, null), water.buildings().getLast());
        assertEquals(new Link(2, 3, 1), water.links().get(2));
        assertEquals(new Route(List.of(2, 3, 4), 2268, 3000), water.routes().get(1));
        assertEquals(18, water.heads());
    }

    @Test
    void theAngleOfALinkIsMeasuredFromThePole() {
        PlanetTemplate water = template(WATER);

        assertEquals(0.012, water.angle(water.links().getLast()), 1e-9);
        assertEquals(0.012 * Math.sin(1.6), water.angle(water.links().getFirst()), 1e-6);
    }

    @Test
    void whatIsMissingIsLeftEmpty() {
        PlanetTemplate one = template("{\"P\": [{\"T\": 2544, \"La\": 1, \"Lo\": 2}]}");

        assertEquals(new PlanetTemplate("", 0, List.of(new Building(2544, 1, 2, 0, null)), List.of(), List.of()), one);
        assertEquals(5, template("{\"CmdCtrLv\": 9, \"P\": [{\"T\": 1, \"La\": 1, \"Lo\": 2}]}").commandCenterLevel());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "Rifter", "{}", "{\"P\": []}", "{\"P\": [null]}", "{\"P\": {\"T\": 1}}",
            "{\"P\": [{\"T\": 1, \"La\": 1}]}",
            "{\"P\": [{\"T\": 1, \"La\": 1, \"Lo\": \"NaN\"}]}",
            "{\"P\": [{\"T\": 1, \"La\": 1, \"Lo\": 1}], \"L\": [{\"S\": 1, \"D\": 2}]}",
            "{\"P\": [{\"T\": 1, \"La\": 1, \"Lo\": 1}], \"L\": [{\"S\": 1, \"D\": 1}]}",
            "{\"P\": [{\"T\": 1, \"La\": 1, \"Lo\": 1}], \"L\": [null]}",
            "{\"P\": [{\"T\": 1, \"La\": 1, \"Lo\": 1}], \"R\": [{\"P\": [0, 1]}]}",
            "{\"P\": [{\"T\": 1, \"La\": 1, \"Lo\": 1}], \"R\": [{\"P\": [1, null]}]}",
            "{\"P\": [{\"T\": 1, \"La\": 1, \"Lo\": 1}], \"R\": [{\"P\": [1]}]}",
            "{\"P\": [{\"T\": 1, \"La\": 1, \"Lo\": 1}], \"R\": [{\"T\": 5}]}"})
    void whatIsNotAWholeTemplateIsRefused(String json) {
        assertEquals(Optional.empty(), PlanetTemplateFormat.read(json));
    }

    private static String buildings(int count) {
        return String.join(",", Collections.nCopies(count, "{\"T\": 1, \"La\": 1, \"Lo\": 1}"));
    }

    @Test
    void aFileWithThousandsOfBuildingsIsRefused() {
        assertEquals(500, template("{\"P\": [" + buildings(500) + "]}")
                .buildings().size());
        assertEquals(Optional.empty(), PlanetTemplateFormat.read(
                "{\"P\": [" + buildings(501) + "]}"));
    }

    @Test
    void aFittedCopyKeepsEverythingElse() {
        PlanetTemplate before = template(WATER);
        String json = PlanetTemplateFormat.changed(WATER, "Water \"small\"", 4, 15);
        PlanetTemplate after = template(json);

        assertEquals("Water \"small\"", after.comment());
        assertEquals(4, after.commandCenterLevel());
        assertEquals(List.of(7, 8, 0, 0, 0, 0), after.buildings().stream().map(Building::heads).toList());
        assertEquals(before.links(), after.links());
        assertEquals(before.routes(), after.routes());
        assertTrue(json.contains("\"Diam\":9000.0") && json.contains("\"Pln\":2016"), json);
    }

    @Test
    void onlyATemplateCanBeChanged() {
        assertThrows(IllegalArgumentException.class, () -> PlanetTemplateFormat.changed("[]", "x", 1, 1));
    }
}
