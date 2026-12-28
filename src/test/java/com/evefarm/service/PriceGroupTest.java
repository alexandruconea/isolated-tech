package com.evefarm.service;

import com.evefarm.model.Ore;
import com.evefarm.model.OreFixture;
import com.evefarm.service.PriceListService.Item;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.evefarm.model.OreFixture.CLEAR_ICICLE;
import static com.evefarm.model.OreFixture.FULLERITE_C50;
import static com.evefarm.model.OreFixture.SCORDITE;
import static com.evefarm.model.OreFixture.VELDSPAR;
import static com.evefarm.model.OreFixture.ZEOLITES;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PriceGroupTest {

    private static final Ore NOT_SOLD = new Ore(9, "Mission Ore", 462, "Veldspar", 0.1, 100, false, null, 0, null, 0,
            Map.of(34, 1L));
    private static final PriceCatalog CATALOG = new PriceCatalog(OreFixture.catalog(VELDSPAR, SCORDITE, CLEAR_ICICLE,
            ZEOLITES, FULLERITE_C50, NOT_SOLD), new PlanetChains(PlanetFixtures.everyRecipe()));

    private static List<String> names(PriceGroup group) {
        return group.items(CATALOG).stream().map(Item::name).toList();
    }

    @Test
    void eachGroupListsItsOwnItems() {
        assertEquals(List.of("Tritanium", "Pyerite", "Mexallon", "Isogen"), names(PriceGroup.MINERALS));
        assertEquals(List.of("Heavy Water", "Liquid Ozone", "Helium Isotopes", "Strontium Clathrates"),
                names(PriceGroup.ICE_PRODUCTS));
        assertEquals(List.of("Atmospheric Gases"), names(PriceGroup.MOON_MATERIALS));
        assertEquals(List.of("Scordite", "Compressed Scordite", "Veldspar", "Compressed Veldspar"),
                names(PriceGroup.ORE), "what can't be sold is left out");
        assertEquals(List.of("Clear Icicle", "Compressed Clear Icicle"), names(PriceGroup.ICE));
        assertEquals(List.of("Zeolites", "Compressed Zeolites"), names(PriceGroup.MOON_ORE));
        assertEquals(List.of("Fullerite-C50", "Compressed Fullerite-C50"), names(PriceGroup.GAS));
        assertEquals(List.of(), names(PriceGroup.YOURS));
    }

    @Test
    void whatIsMadeOnPlanetsGoesFromTheRawResourcesToTheMostAdvanced() {
        List<String> planetary = names(PriceGroup.PLANETARY);
        assertEquals("Aqueous Liquids", planetary.getFirst());
        assertEquals("Wetware Mainframe", planetary.getLast());
        assertEquals(15 + 15 + 24 + 21 + 8, planetary.size());
    }

    @Test
    void compressedOreHasItsOwnVolume() {
        assertEquals(new Item(62516, "Compressed Veldspar", 0.001), PriceGroup.ORE.items(CATALOG).get(3));
    }

    @Test
    void anItemOpensInTheGroupThatHasIt() {
        assertEquals(PriceGroup.MINERALS, PriceGroup.of(34, CATALOG));
        assertEquals(PriceGroup.ORE, PriceGroup.of(62516, CATALOG));
        assertEquals(PriceGroup.GAS, PriceGroup.of(62399, CATALOG));
        assertEquals(PriceGroup.PLANETARY, PriceGroup.of(9848, CATALOG));
        assertEquals(PriceGroup.YOURS, PriceGroup.of(587, CATALOG));
    }
}
