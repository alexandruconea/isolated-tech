package com.evefarm.ui;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreFixture;
import com.evefarm.model.OreKind;
import com.evefarm.model.OrePlace;
import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.RefiningSetup;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.MarketPriceService.Traded;
import com.evefarm.service.OreValues;
import com.evefarm.service.OreValues.Row;
import com.evefarm.service.OreValues.Sale;
import com.evefarm.service.OreValues.Terms;
import com.evefarm.service.Refining;
import com.evefarm.ui.column.Isk;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.evefarm.model.OreFixture.OMBER;
import static com.evefarm.model.OreFixture.SCORDITE;
import static com.evefarm.model.OreFixture.VELDSPAR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreValuesTableModelTest {

    private static final OreCatalog CATALOG = OreFixture.catalog(VELDSPAR, SCORDITE, OMBER);
    private static final Refining HALF = new Refining(RefiningSetup.fixed(0.5, 0.9), skill -> 0);

    private static Prices prices(Map<Integer, Double> prices) {
        return new Prices(MarketPlace.JITA, Map.of(), prices.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, price -> new Traded(price.getValue(), 1e9, null))),
                Instant.EPOCH, false, 0);
    }

    private static List<OreValueLine> lines(Prices prices) {
        List<Row> rows = List.of(VELDSPAR, SCORDITE, OMBER).stream().map(ore -> OreValues.row(ore, CATALOG, prices, HALF,
                new Terms(MarketPrice.TRADED, 1_000, 100, 0))).toList();
        return OreValueLine.of(rows, CATALOG, prices, MarketPrice.TRADED);
    }

    private static Object cell(OreValuesTableModel model, int row, String column) {
        int index = IntStream.range(0, model.columns().size())
                .filter(i -> model.columns().get(i).key().equals(column)).findFirst().orElseThrow();
        return model.getValueAt(row, index);
    }

    @Test
    void theOreThatBringsMostComesFirst() {
        List<OreValueLine> lines = lines(prices(Map.of(34, 4.0, 35, 20.0)));

        assertEquals(List.of("Scordite", "Veldspar", "Omber"),
                lines.stream().map(line -> line.row().ore().name()).toList());
        assertEquals("Pyerite", lines.getFirst().materials().getFirst().name(), "the material worth most first");
        OreValuesTableModel model = new OreValuesTableModel(OreKind.ORE);
        model.setRows(lines);
        assertEquals("Refine", cell(model, 0, "way"));
        assertEquals("93.33", cell(model, 0, "iskPerM3").toString());
        assertEquals("560,000", cell(model, 0, "iskPerHour").toString());
        assertEquals("5,000", cell(model, 0, "material34").toString());
        assertNull(cell(model, 0, "material37"));
        assertEquals("3,666", cell(model, 0, "material35").toString());
        assertEquals("", cell(model, 0, "rawOfRefined"), "there is no price for it raw");
    }

    @Test
    void onlyTheHighestValuesAreHighlighted() {
        Isk shown = OreValuesTableModel.isk(new Sale(500.0, null), 400);
        assertTrue(shown.isGain());
        assertFalse(OreValuesTableModel.isk(new Sale(300.0, null), 400).isGain());
        Isk doubted = OreValuesTableModel.isk(new Sale(500.0, "There is only 1 sell order"), 400);
        assertFalse(doubted.isGain());
        assertEquals("There is only 1 sell order", doubted.doubt());
        assertEquals("", OreValuesTableModel.isk(new Sale(null, null), 400).toString());
    }

    @Test
    void differencesFromRefiningNeedBothValues() {
        Sale refined = new Sale(200.0, null);
        assertEquals("-25.0%", OreValuesTableModel.share(new Sale(150.0, null), refined));
        assertEquals("", OreValuesTableModel.share(new Sale(150.0, "Nobody bought it"), refined));
        assertEquals("", OreValuesTableModel.share(refined, new Sale(null, null)));
        assertEquals("", OreValuesTableModel.share(refined, new Sale(0.0, null)));
    }

    @Test
    void numbersAreWrittenWithoutEmptyDecimals() {
        assertEquals("1,000", OreValuesTableModel.number(1_000));
        assertEquals("0.1", OreValuesTableModel.number(0.1));
        assertEquals("12.35", OreValuesTableModel.number(12.345678));
        assertEquals("90.6%", OreValuesTableModel.percent(0.906));
    }

    @Test
    void whereItIsFoundIsShortened() {
        OreFound found = new OreFound(List.of(new OrePlace(Space.NULL, null, "Prospecting arrays"),
                new OrePlace(Space.HIGH, "AC", "Belts"), new OrePlace(Space.HIGH, "G", null),
                new OrePlace(Space.WORMHOLE, null, null)));

        assertEquals(List.of(Space.HIGH, Space.NULL, Space.WORMHOLE), found.spaces());
        assertEquals("High ACG", found.mark(Space.HIGH));
        assertEquals("Null", found.mark(Space.NULL));
        assertEquals("WH", found.mark(Space.WORMHOLE));
        assertEquals("Null-sec: Prospecting arrays\nHigh-sec: Amarr, Caldari - Belts\nHigh-sec: Gallente\nWormholes",
                found.toolTip());
        assertNull(new OreFound(List.of()).toolTip());
    }

    @Test
    void theStripSaysWhatAMaterialDid() {
        assertEquals("Tritanium: 4.00 ISK, up 5.0% in 7 days. Click to see its price history",
                PriceStrip.describe("Tritanium", 4.0, 0.05));
        assertEquals("Tritanium: 4.00 ISK. Click to see its price history",
                PriceStrip.describe("Tritanium", 4.0, null));
        assertEquals("Morphite: no price. Click to see its price history",
                PriceStrip.describe("Morphite", null, null));
    }

    @Test
    void eachKindHasItsOwnColumns() {
        assertTrue(new OreValuesTableModel(OreKind.MOON).columns().stream()
                .anyMatch(column -> column.key().equals("rarity")));
        List<String> gas = new OreValuesTableModel(OreKind.GAS).columns().stream().map(column -> column.key()).toList();
        assertFalse(gas.contains("refined") || gas.contains("yield"));
        assertTrue(gas.contains("decompressed"));
        assertEquals(20, OreValuesTableModel.materials(OreKind.MOON).size());
    }
}
