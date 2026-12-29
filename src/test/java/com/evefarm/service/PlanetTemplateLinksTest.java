package com.evefarm.service;

import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.service.PlanetTemplateLinks.Use;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static com.evefarm.service.PlanetFixtures.AQUEOUS_LIQUIDS;
import static com.evefarm.service.PlanetFixtures.COOLANT;
import static com.evefarm.service.PlanetFixtures.ELECTROLYTES;
import static com.evefarm.service.PlanetFixtures.WATER;
import static com.evefarm.service.PlanetTemplateFixtures.CATALOG;
import static com.evefarm.service.PlanetTemplateFixtures.work;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetTemplateLinksTest {

    private static final int RADIUS = 5_000;
    private static final double LIQUIDS = CATALOG.item(AQUEOUS_LIQUIDS).volume();

    private final PlanetTemplateWork factories = work(PlanetTemplateFixtures.COOLANT);
    private final PlanetTemplateWork miner = work(PlanetTemplateFixtures.WATER.replace("\"R\": [", """
            "R": [{"P": [1, 3], "T": 2268, "Q": 500}, {"P": [2, 3], "T": 2268, "Q": 400}, """));

    private static Use use(PlanetTemplateWork work, int link, double perHead) {
        return new PlanetTemplateLinks(work, RADIUS, perHead).use(work.template().links().get(link));
    }

    @Test
    void aLinkTakesMoreTheLongerItIs() {
        Use use = use(factories, 0, 0);

        assertEquals(59.85, use.km(), 0.01);
        assertEquals(15 + 0.2 * use.km(), use.cpu(), 1e-9);
        assertEquals(10 + 0.15 * use.km(), use.power(), 1e-9);
        PlanetTemplateLinks onALargerOne = new PlanetTemplateLinks(factories, 2 * RADIUS, 0);
        assertEquals(2 * use.km(), onALargerOne.use(factories.template().links().getFirst()).km(), 1e-9);
        assertEquals(2 * (15 + 0.4 * use.km()), onALargerOne.cpu(), 1e-9);
        assertEquals(2 * (10 + 0.3 * use.km()), onALargerOne.power(), 1e-9);
    }

    @Test
    void whatGoesBothWaysCounts() {
        Use use = use(factories, 0, 0);

        // 40 units of each input and 5 of what is made, once an hour
        assertEquals(40 * CATALOG.item(WATER).volume() + 40 * CATALOG.item(ELECTROLYTES).volume()
                + 5 * CATALOG.item(COOLANT).volume(), use.volume(), 1e-9);
        assertEquals(1_250, use.capacity());
        assertEquals(use.volume() / 1_250, use.share(), 1e-9);
        assertEquals(Set.of(WATER, ELECTROLYTES, COOLANT), use.items());
        assertFalse(use.isEstimate());
    }

    @Test
    void whatOnlyPassesThroughCountsToo() {
        // 3,000 units twice an hour for each of the two factories
        Use use = use(miner, 2, 0);
        assertEquals(12_000 * LIQUIDS, use.volume(), 1e-9);
        assertEquals(2_500, use.capacity(), "twice as much with each level");
        assertEquals(15 + 0.2 * use.km() * Math.pow(2, 1.4), use.cpu(), 1e-9);

        assertEquals(6_000 * LIQUIDS + 40 * CATALOG.item(WATER).volume(), use(miner, 3, 0).volume(), 1e-9);
        assertEquals(Set.of(WATER), use(miner, 4, 0).items());
    }

    @Test
    void anExtractorBringsWhatItsHeadsDo() {
        assertEquals(10 * 700 * LIQUIDS, use(miner, 0, 700).volume(), 1e-9);
        assertEquals(8 * 700 * LIQUIDS, use(miner, 1, 700).volume(), 1e-9);
        assertTrue(use(miner, 0, 700).isEstimate());

        // or its share of what the factories take
        assertEquals(12_000 * 10 / 18.0 * LIQUIDS, use(miner, 0, 0).volume(), 1e-9);
    }

    @Test
    void withoutARouteNothingIsCarried() {
        Use use = use(work(PlanetTemplateFixtures.WATER), 0, 700);

        assertEquals(0, use.volume());
        assertEquals(Set.of(), use.items());
        assertTrue(use.cpu() > 15);
    }

    @Test
    void anExtractorNobodyWaitsForSaysOnlyWhatItSends() {
        PlanetTemplateWork alone = work("""
                {"P": [{"T": 2848, "La": 1, "Lo": 0, "H": 10, "S": 2268}, {"T": 2544, "La": 1, "Lo": 0.1}],
                 "L": [{"S": 1, "D": 2, "Lv": 0}], "R": [{"P": [1, 2], "T": 2268, "Q": 1}]}""");

        assertEquals(0, use(alone, 0, 0).volume());
        assertEquals(Set.of(AQUEOUS_LIQUIDS), use(alone, 0, 0).items());
        assertEquals(10 * 300 * LIQUIDS, use(alone, 0, 300).volume(), 1e-9);
    }

    @Test
    void aLinkIsOnTheRoutesThatPassOverIt() {
        Link last = miner.template().links().getLast();

        assertEquals(2, miner.template().routes().stream().filter(last::isOn).count());
        assertEquals(0, factories.template().routes().stream().filter(new Link(0, 1, 0)::isOn).count());
    }
}
