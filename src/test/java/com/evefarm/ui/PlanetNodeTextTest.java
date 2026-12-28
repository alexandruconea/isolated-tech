package com.evefarm.ui;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.service.PlanetScheme;
import com.evefarm.service.PlanetScheme.Item;
import com.evefarm.service.PlanetScheme.Kind;
import com.evefarm.service.PlanetScheme.Node;
import com.evefarm.service.PlanetsThere;
import com.evefarm.ui.PlanetNodeText.Around;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetNodeTextTest {

    private static final PlanetScheme SCHEME = new PlanetScheme(SavedPlanets.CHAINS);
    private static final Node ROBOTICS = new Item(SavedPlanets.id("Robotics"));

    private static Around uedama(PlanetType... types) {
        List<Planet> planets = IntStream.range(0, types.length)
                .mapToObj(index -> new Planet(1, index + 1, types[index], 3_000)).toList();
        return new Around("Uedama", PlanetsThere.in(List.of(new PlanetSystem(1, "Uedama", "0.5", Space.HIGH,
                "Ihilakken", "The Citadel", false, planets))));
    }

    private static PlanetNodeText text(Node node, Around around) {
        return PlanetNodeText.of(node, SCHEME, SavedPlanets.CHAINS, around);
    }

    @Test
    void withNothingChosenItSaysWhatThePlaceIsGoodFor() {
        assertEquals("Uedama has all 15 raw resources, enough for all 68 products.",
                text(null, uedama(PlanetType.values())).second());
        assertEquals("Uedama has 5 of the 15 raw resources, enough for 11 of the 68 products.",
                text(null, uedama(PlanetType.BARREN)).second());
        assertEquals("", text(null, null).second());
        assertFalse(text(null, null).product());
    }

    @Test
    void aPlanetSaysWhereItIsAndWhatItGives() {
        PlanetNodeText here = text(new Kind(PlanetType.GAS), uedama(PlanetType.GAS, PlanetType.LAVA, PlanetType.GAS));

        assertEquals("Gas", here.title());
        assertEquals("2 in Uedama: Uedama I, Uedama III", here.kind());
        assertEquals("Its raw resources are Aqueous Liquids, Base Metals, Ionic Solutions, Noble Gas and "
                + "Reactive Gas.", here.first());
        assertEquals("Enough by itself for Condensates, Coolant, Oxides, Synthetic Oil and Water-Cooled CPU.",
                here.second());
        assertEquals("None in Uedama", text(new Kind(PlanetType.ICE), uedama(PlanetType.GAS)).kind());
        assertEquals("Planet", text(new Kind(PlanetType.ICE), null).kind());
    }

    @Test
    void aRawResourceSaysWhereItIsExtracted() {
        Node colonies = new Item(SavedPlanets.id("Planktic Colonies"));

        PlanetNodeText missing = text(colonies, uedama(PlanetType.GAS));
        assertEquals("P0  ·  Raw resources", missing.kind());
        assertEquals("1 Basic Industry Facility turns 3,000 Planktic Colonies into 20 Biomass every 30 minutes.",
                missing.first());
        assertEquals("Uedama has none of it. Extracted on Ice and Oceanic planets.", missing.second());
        assertTrue(missing.warning());

        assertEquals("Extracted on Ice and Oceanic planets.", text(colonies, uedama(PlanetType.ICE)).second());
        assertFalse(text(colonies, null).warning());
    }

    @Test
    void aProductSaysHowItIsMadeAndWhatIsMissing() {
        PlanetNodeText anywhere = text(ROBOTICS, null);
        assertTrue(anywhere.product());
        assertEquals("P3  ·  Specialized commodities", anywhere.kind());
        assertEquals("1 Advanced Industry Facility turns 10 Consumer Electronics and 10 Mechanical Parts into 3 "
                + "Robotics every hour.", anywhere.first());
        assertEquals("It all starts from Base Metals, Heavy Metals, Noble Metals and Non-CS Crystals.",
                anywhere.second());
        assertFalse(anywhere.warning());

        PlanetNodeText missing = text(ROBOTICS, uedama(PlanetType.BARREN));
        assertEquals("Uedama has no Heavy Metals and Non-CS Crystals.", missing.second());
        assertTrue(missing.warning());
        assertFalse(text(ROBOTICS, uedama(PlanetType.PLASMA)).warning());
    }

    @Test
    void theMostAdvancedNeedABarrenOrATemperatePlanet() {
        PlanetType[] others = Arrays.stream(PlanetType.values()).filter(type -> !type.hostsHighTech())
                .toArray(PlanetType[]::new);
        int advanced = SavedPlanets.CHAINS.items(PlanetTier.P4).stream().map(item -> item.typeId())
                .filter(typeId -> !SavedPlanets.CHAINS.raws(typeId).contains(SavedPlanets.id("Autotrophs")))
                .findFirst().orElseThrow();

        assertEquals("Uedama has no Barren or Temperate planet, the only ones where it is made.",
                text(new Item(advanced), uedama(others)).second());
        assertTrue(text(new Item(advanced), uedama(others)).first().startsWith("1 High-Tech Production Plant turns "));
    }
}
