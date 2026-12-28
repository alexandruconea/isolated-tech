package com.evefarm.ui;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreFixture;
import com.evefarm.model.Refinery;
import com.evefarm.model.Refinery.Implant;
import com.evefarm.model.Refinery.Location;
import com.evefarm.model.Refinery.Rig;
import com.evefarm.model.RefiningSetup;
import com.evefarm.model.SellingFees;
import com.evefarm.model.TradeHub;
import com.evefarm.service.GasReactionService.Reactions;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.MarketPriceService.Traded;
import com.evefarm.service.OreAssets.Place;
import com.evefarm.service.OrePile.Form;
import com.evefarm.service.OrePile.Stack;
import com.evefarm.service.OreShopping.Plan;
import com.evefarm.service.OreShopping.Purchase;
import com.evefarm.service.OreValues.Sale;
import com.evefarm.service.Refining;
import com.evefarm.service.RefiningGroup;
import com.evefarm.service.RefiningPlan;
import com.evefarm.ui.Figures.Figure;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.util.DateUtil;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.evefarm.model.OreFixture.SCORDITE;
import static com.evefarm.model.OreFixture.VELDSPAR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefiningTabsTest {

    private static final Instant NOON = Instant.parse("2026-12-25T12:00:00Z");
    private static final OreCatalog CATALOG = OreFixture.catalog(VELDSPAR, SCORDITE);
    private static final RefiningSetup TATARA = new RefiningSetup(true, 0.9, 0.9, null, Implant.RX_804,
            Refinery.TATARA, Location.NULL, Rig.T2, Rig.NONE, Rig.T1, 0);
    private static final RefiningSetup STATION = new RefiningSetup(true, 0.9, 0.9, 1L, Implant.NONE, Refinery.STATION,
            Location.HIGH, Rig.T2, Rig.T2, Rig.T2, 0);

    private static List<String> lines(List<Figure> figures) {
        return figures.stream().map(figure -> figure.label() + " | " + figure.value() + " | " + figure.note()).toList();
    }

    private static RefiningPlan plan(Sale refineAll, Sale sellAll, Sale best) {
        return new RefiningPlan(List.of(), Map.of(), refineAll, sellAll, best);
    }

    private static Sale sale(double value) {
        return new Sale(value, null);
    }

    private static OreMarket.Loaded loaded(Map<Integer, Double> prices) {
        Prices traded = new Prices(MarketPlace.JITA, Map.of(), prices.entrySet().stream().collect(
                Collectors.toMap(Map.Entry::getKey, price -> new Traded(price.getValue(), 1e9, null))), NOON, false, 0);
        return new OreMarket.Loaded(CATALOG, Reactions.NONE, traded, new SellingFees(null, 0.05, 0.03),
                new Refining(RefiningSetup.fixed(0.5, 0.9), skill -> 0));
    }

    @Test
    void theBestWayIsComparedWithRefiningEverything() {
        assertEquals(List.of("Refine it all | 1,000 ISK | ", "Sell it as it is | 900 ISK | ",
                "The best way for each | 1,250 ISK | 25.0% more than refining it all"),
                lines(RefiningPileTab.figures(plan(sale(1_000), sale(900), sale(1_250)))));
        assertEquals("The best way for each | 1,000 ISK | the same as refining it all",
                lines(RefiningPileTab.figures(plan(sale(1_000), sale(900), sale(1_000)))).getLast());
        assertEquals(List.of("Refine it all | - | ", "Sell it as it is | - | ", "The best way for each | - | "),
                lines(RefiningPileTab.figures(RefiningPlan.NOTHING)));
    }

    @Test
    void aTotalThatCantBeTrustedSaysWhy() {
        Figure doubted = RefiningPileTab.figures(plan(new Sale(1_000.0, "Tritanium: nobody bought it"), sale(900),
                sale(1_250))).getFirst();
        assertEquals("Tritanium: nobody bought it", doubted.toolTip());
        assertEquals(UiColors.muted(), doubted.color());
        assertEquals("", RefiningPileTab.figures(plan(new Sale(1_000.0, "Tritanium: nobody bought it"), sale(900),
                sale(1_250))).getLast().note());
    }

    @Test
    void whatYouHaveIsWorkedOutFromTheText() {
        PriceTerms.Terms terms = new PriceTerms.Terms(MarketPrice.TRADED, true);
        RefiningPileTab.Result result = RefiningPileTab.Result.of("300 Scordite\n100 Tritanium\nJunk",
                loaded(Map.of(34, 4.0, 35, 20.0)), terms, false);

        assertEquals(List.of("Junk"), result.pile().unknown());
        RefinedMaterialsTableModel materials = new RefinedMaterialsTableModel();
        materials.setRows(result.materials());
        assertEquals(List.of("Pyerite", "165", "20.00", "3,300", "1.65 m3"), IntStream.range(0, 5)
                .mapToObj(column -> materials.getValueAt(0, column).toString()).toList(), "the one worth most first");
        assertEquals("325", materials.getValueAt(1, 1).toString(), "with the Tritanium that was already there");
        assertEquals((165 * 20 + 325 * 4) * 0.92, result.plan().refineAll().value(), 1e-6);
        assertEquals(0.05, new PriceTerms.Terms(MarketPrice.BUY_MAX, true).fees(new SellingFees(null, 0.05, 0.03)));
        assertEquals(0, new PriceTerms.Terms(MarketPrice.TRADED, false).fees(new SellingFees(null, 0.05, 0.03)));
    }

    @Test
    void theOreOfAPlaceIsWrittenLikeTheOnePastedFromEve() {
        Place jita = new Place("Jita IV - Moon 4", List.of(new Stack(VELDSPAR, Form.RAW, 150),
                new Stack(VELDSPAR, Form.COMPRESSED, 900)));
        assertEquals("Veldspar\t150\nCompressed Veldspar\t900", RefiningPileTab.list(jita));
        assertTrue(RefiningPileTab.describe(jita).startsWith("Jita IV - Moon 4  ·  "));
    }

    @Test
    void onlyTheFirstUnknownLinesAreNamed() {
        assertEquals(" ", PasteBox.describeUnknown(List.of()));
        assertEquals("Left out: A, B, C", PasteBox.describeUnknown(List.of("A", "B", "C")));
        assertEquals("Left out: A, B, C and 2 more", PasteBox.describeUnknown(List.of("A", "B", "C", "D", "E")));
    }

    @Test
    void theOreToBuyIsComparedWithBuyingTheMinerals() {
        Purchase veldspar = new Purchase(62516, "Compressed Veldspar", 1_000, 7, 1, true);
        assertEquals(List.of("Buy the ore and refine it | 7,500 ISK | 1.0 m3 to haul",
                "Buy the minerals themselves | 10,000 ISK | 25.0 m3 to haul", "You save | 2,500 ISK | 25.0%"),
                lines(RefiningNeedsTab.figures(new Plan(List.of(veldspar), Map.of(), Map.of(), 500, 10_000.0, 25))));
        assertEquals("You save | - | Not everything is on sale", lines(RefiningNeedsTab.figures(
                new Plan(List.of(veldspar), Map.of(), Map.of(34, 5L), 0, 10_000.0, 25))).getLast());
        assertEquals("Buy the minerals themselves | - | ", lines(RefiningNeedsTab.figures(
                new Plan(List.of(veldspar), Map.of(), Map.of(), 0, null, 0))).get(1));
        Figure loss = RefiningNeedsTab.figures(new Plan(List.of(veldspar), Map.of(), Map.of(), 0, 3_500.0, 25))
                .getLast();
        assertEquals("-3,500 ISK", loss.value());
        assertEquals(TableStyler.lossColor(), loss.color());
        assertEquals(3, RefiningNeedsTab.figures(Plan.NOTHING).size());
    }

    @Test
    void whatElseTheOreGivesIsNotNeeded() {
        OreNeedsTableModel model = new OreNeedsTableModel();
        model.setRows(List.of(new OreNeedsTableModel.Row(34, "Tritanium", 1_000, 200, 50),
                new OreNeedsTableModel.Row(35, "Pyerite", 0, 50, 0)));
        assertEquals("1,150", model.getValueAt(0, 2).toString());
        assertNull(model.getValueAt(1, 1));
        assertNull(model.getValueAt(1, 4));
    }

    @Test
    void theRefineryIsDescribedInWords() {
        assertEquals("What each character gets with their own skills and implant. Refined in: Tatara, null-sec or "
                + "wormhole, with rigs: T2 for ore, None for ice and T1 for moon ore. Change it with the Refining "
                + "button.", RefiningYieldsTab.describe(TATARA));
        assertEquals("What each character gets with their own skills and implant. Refined in: NPC station. Change it "
                + "with the Refining button.", RefiningYieldsTab.describe(STATION));
    }

    @Test
    void theButtonSaysHowTheYieldIsWorkedOut() {
        assertEquals("90.6% for everything", RefiningSetupButton.describe(
                new Refining(RefiningSetup.fixed(0.906, 0.95), skill -> 5), null));
        assertEquals("Up to 90.6%, all skills at V in Tatara", RefiningSetupButton.describe(
                new Refining(TATARA, skill -> 5), null));
        assertEquals("Up to 50.0%, Rand in NPC station", RefiningSetupButton.describe(
                new Refining(STATION, skill -> 0), "Rand"));
    }

    @Test
    void theColumnsOfTheYieldsHaveShortNames() {
        assertEquals("Simple", RefiningYieldsTableModel.shortName(RefiningGroup.SIMPLE));
        assertEquals("Mercoxit", RefiningYieldsTableModel.shortName(RefiningGroup.MERCOXIT));
        assertEquals("R64", RefiningYieldsTableModel.shortName(RefiningGroup.EXCEPTIONAL));
        assertEquals("Ice", RefiningYieldsTableModel.shortName(RefiningGroup.ICE));
        assertEquals("Gas", RefiningYieldsTableModel.shortName(RefiningGroup.GAS));
    }

    @Test
    void theStatusSaysWhoseAndHowOldThePricesAre() {
        String noon = DateUtil.format(NOON);
        assertEquals("Prices of Amarr from " + noon + ".", PriceLoader.status(
                new Prices(MarketPlace.of(TradeHub.AMARR), Map.of(), Map.of(), NOON, false, 0)));
        assertEquals("Couldn't read new prices. These are from " + noon + ". Couldn't read what was traded of 3 items.",
                PriceLoader.status(new Prices(MarketPlace.JITA, Map.of(), Map.of(), NOON, true, 3)));
        assertEquals("No prices could be read - see the log.", PriceLoader.status(Prices.NONE));
    }
}
