package com.evefarm.service;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreFixture;
import com.evefarm.model.OreKind;
import com.evefarm.model.Refinery;
import com.evefarm.model.Refinery.Implant;
import com.evefarm.model.Refinery.Location;
import com.evefarm.model.Refinery.Rig;
import com.evefarm.model.RefiningSetup;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.MarketPriceService.Traded;
import com.evefarm.service.OrePile.Form;
import com.evefarm.service.OrePile.Stack;
import com.evefarm.service.OreValues.Way;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.evefarm.model.OreFixture.CLEAR_ICICLE;
import static com.evefarm.model.OreFixture.FULLERITE_C50;
import static com.evefarm.model.OreFixture.SCORDITE;
import static com.evefarm.model.OreFixture.VELDSPAR;
import static com.evefarm.model.OreFixture.ZEOLITES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class RefiningTest {

    private static final OreCatalog CATALOG = OreFixture.catalog(VELDSPAR, SCORDITE);

    private static RefiningSetup setup(Refinery refinery, Location location, Rig rig, Implant implant) {
        return new RefiningSetup(true, 0.5, 0.9, null, implant, refinery, location, rig, Rig.NONE, rig, 0);
    }

    static Prices prices(Map<Integer, Double> prices) {
        Map<Integer, Traded> traded = new HashMap<>();
        prices.forEach((typeId, price) -> traded.put(typeId, new Traded(price, 1_000, null)));
        return new Prices(MarketPlace.JITA, Map.of(), traded, Instant.EPOCH, false, 0);
    }

    @Test
    void theBestRefineryGives906Percent() {
        Refining best = new Refining(setup(Refinery.TATARA, Location.NULL, Rig.T2, Implant.RX_804),
                Refining.ALL_AT_FIVE);
        assertEquals(RefiningSetup.BEST_YIELD, best.yieldOf(VELDSPAR), 0.0005);
        assertEquals(RefiningSetup.BEST_GAS_YIELD, best.yieldOf(FULLERITE_C50), 1e-9);
        assertEquals(0.50 * 1.055 * 1.15 * 1.10 * 1.10 * 1.04, best.yieldOf(CLEAR_ICICLE), 1e-9,
                "no rig for ice is fitted");
        assertEquals(best.yieldOf(VELDSPAR), best.yieldOf(ZEOLITES), 1e-9);
    }

    @Test
    void aStationHasNoRigsAndCantDecompressGas() {
        Refining station = new Refining(setup(Refinery.STATION, Location.NULL, Rig.T2, Implant.NONE), skill -> 0);
        assertEquals(0.5, station.yieldOf(VELDSPAR), 1e-9);
        assertEquals(0, station.gasYield());
    }

    @Test
    void theSkillsOfTheOreCount() {
        Map<Integer, Integer> levels = Map.of(Refining.REPROCESSING, 5, Refining.REPROCESSING_EFFICIENCY, 4,
                OreFacts.skill(VELDSPAR), 3, Refining.GAS_DECOMPRESSION, 2);
        Refining refining = new Refining(setup(Refinery.ATHANOR, Location.LOW, Rig.T1, Implant.RX_801),
                skill -> levels.getOrDefault(skill, 0));

        assertEquals(0.51 * 1.06 * 1.02 * 1.15 * 1.08 * 1.06 * 1.01, refining.yieldOf(VELDSPAR), 1e-9);
        assertEquals(0.51 * 1.06 * 1.02 * 1.15 * 1.08 * 1.01, refining.yieldOf(ZEOLITES), 1e-9);
        assertEquals(0.51 * 1.06 * 1.02 * 1.15 * 1.08 * 1.01, refining.yieldOf(OreKind.ORE, null), 1e-9);
        assertEquals(0.86, refining.gasYield(), 1e-9);
    }

    @Test
    void oneYieldCanBeTypedForEverything() {
        Refining refining = new Refining(RefiningSetup.fixed(0.84, 0.88), skill -> 0);
        assertEquals(0.84, refining.yieldOf(VELDSPAR));
        assertEquals(0.84, refining.yieldOf(CLEAR_ICICLE));
        assertEquals(0.88, refining.yieldOf(FULLERITE_C50));
    }

    @Test
    void onlyFullPortionsAreRefinedAndTheRestIsRoundedDown() {
        Refining refining = new Refining(RefiningSetup.fixed(0.7, 0.9), skill -> 0);
        assertEquals(Map.of(34, 105L, 35, 77L), refining.refine(SCORDITE, 199));
        assertEquals(Map.of(34, 1_050L, 35, 770L), refining.refine(SCORDITE, 1_000));
        assertEquals(Map.of(), refining.refine(SCORDITE, 99));
        assertEquals(Map.of(), refining.refine(FULLERITE_C50, 1_000));
    }

    @Test
    void eachStackIsRefinedOrSoldWhicheverPaysMore() {
        Refining refining = new Refining(RefiningSetup.fixed(0.5, 0.9), skill -> 0);
        Prices prices = prices(Map.of(34, 4.0, 35, 20.0, VELDSPAR.typeId(), 5.0, 62516, 9.0, 62520, 2.0));
        RefiningPlan plan = RefiningPlan.of(pile(new Stack(VELDSPAR, Form.RAW, 250),
                new Stack(SCORDITE, Form.COMPRESSED, 1_000)), CATALOG, refining, prices, MarketPrice.TRADED, 0, true);

        RefiningPlan.Line veldspar = plan.lines().getFirst();
        assertEquals(2 * 400 * 0.5 * 4, veldspar.refined().value(), 1e-9);
        assertEquals(1_250, veldspar.asItIs().value());
        assertEquals(2_250, veldspar.compressed().value());
        assertEquals(50, veldspar.leftOver());
        assertEquals(Way.COMPRESSED, veldspar.way());

        RefiningPlan.Line scordite = plan.lines().get(1);
        assertEquals(750 * 4 + 550 * 20, scordite.refined().value(), 1e-9);
        assertEquals(2_000, scordite.asItIs().value());
        assertNull(scordite.compressed().value(), "it already is");
        assertEquals(Way.REFINE, scordite.way());

        assertEquals(Map.of(34, 750L, 35, 550L), plan.materials(), "only what is worth refining");
        assertEquals(1_600 + 14_000, plan.refineAll().value(), 1e-9);
        assertEquals(1_250 + 2_000, plan.sellAll().value(), 1e-9);
        assertEquals(2_250 + 14_000, plan.best().value(), 1e-9);
        RefiningPlan everything = RefiningPlan.of(pile(new Stack(VELDSPAR, Form.RAW, 250)), CATALOG, refining,
                prices, MarketPrice.TRADED, 0.1, false);
        assertEquals(Map.of(34, 400L), everything.materials());
        assertEquals(1_440, everything.refineAll().value(), 1e-9);
    }

    @Test
    void mineralsAlreadyThereCountInEveryTotal() {
        Refining refining = new Refining(RefiningSetup.fixed(0.5, 0.9), skill -> 0);
        Prices prices = prices(Map.of(34, 4.0, VELDSPAR.typeId(), 5.0));
        RefiningPlan plan = RefiningPlan.of(new OrePile(List.of(new Stack(VELDSPAR, Form.RAW, 100)),
                Map.of(34, 1_000L), List.of()), CATALOG, refining, prices, MarketPrice.TRADED, 0.1, true);
        assertEquals(Map.of(34, 1_200L), plan.materials());
        assertEquals(0.9 * (800 + 4_000), plan.refineAll().value(), 1e-9);
        assertEquals(0.9 * (500 + 4_000), plan.sellAll().value(), 1e-9);
        assertEquals(0.9 * (800 + 4_000), plan.best().value(), 1e-9);
    }

    private static OrePile pile(Stack... stacks) {
        return new OrePile(List.of(stacks), Map.of(), List.of());
    }

    @Test
    void theRefineryTaxIsTakenFromWhatIsRefined() {
        RefiningSetup taxed = new RefiningSetup(false, 0.5, 0.9, null, Implant.NONE, Refinery.TATARA, Location.HIGH,
                Rig.NONE, Rig.NONE, Rig.NONE, 0.05);
        RefiningPlan plan = RefiningPlan.of(pile(new Stack(VELDSPAR, Form.RAW, 100)), CATALOG,
                new Refining(taxed, skill -> 0), prices(Map.of(34, 4.0)), MarketPrice.TRADED, 0, true);
        assertEquals(760, plan.refineAll().value(), 1e-9);
        assertEquals(Way.REFINE, plan.lines().getFirst().way());
        assertNull(plan.lines().getFirst().asItIs().value());
    }

    @Test
    void whatNobodyBuysIsNeverTheBestWay() {
        Refining refining = new Refining(RefiningSetup.fixed(0.5, 0.9), skill -> 0);
        Prices prices = prices(Map.of(34, 4.0));
        RefiningPlan plan = RefiningPlan.of(pile(new Stack(VELDSPAR, Form.RAW, 20_000)), CATALOG, refining,
                prices, MarketPrice.TRADED, 0, true);
        assertFalse(plan.refineAll().counts(), "the total can't be trusted either");
        RefiningPlan.Line line = plan.lines().getFirst();
        assertEquals(200 * 400 * 0.5 * 4, line.refined().value());
        assertEquals("Tritanium: only 30,000 were bought in the last 30 days", line.refined().doubt());
        assertNull(line.way());
        assertNull(line.best());
    }
}
