package com.evefarm.service;

import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreFixture;
import com.evefarm.service.OrePile.Form;
import com.evefarm.service.OrePile.Stack;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.evefarm.model.OreFixture.CLEAR_ICICLE;
import static com.evefarm.model.OreFixture.SCORDITE;
import static com.evefarm.model.OreFixture.VELDSPAR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrePileTest {

    private static final OreCatalog CATALOG = OreFixture.catalog(VELDSPAR, SCORDITE, CLEAR_ICICLE,
            OreFixture.ore(17470, "Veldspar II-Grade", 462, "Veldspar", 0.1, 100, 62517, 62569, Map.of(34, 420L)));

    private static List<Stack> stacks(String text) {
        return OrePile.parse(text, CATALOG).stacks();
    }

    @Test
    void aListCanBeTypedInManyWays() {
        Stack thousand = new Stack(VELDSPAR, Form.RAW, 1_000);
        assertTrue(Stream.of("Veldspar 1000", "Veldspar 1,000", "Veldspar x1000", "Veldspar x 1 000", "1000 Veldspar",
                        "1000x Veldspar", "1k veldspar", "Veldspar * 1000", "Veldspar: 1000", "100m3 Veldspar",
                        "100 m3 of Veldspar", "Veldspar 100 m3", "0.1k m³ Veldspar", "  VELDSPAR   1'000 ")
                .allMatch(line -> {
                    assertEquals(List.of(thousand), stacks(line), line);
                    return true;
                }));
        assertEquals(List.of(new Stack(VELDSPAR, Form.RAW, 1)), stacks("Veldspar"));
    }

    @Test
    void aCopyFromTheInventoryIsRead() {
        OrePile pile = OrePile.parse("""
                Veldspar\t12,345\tVeldspar\t\t\t1,234.50 m3\t49,380.00 ISK
                Compressed Scordite\t700\tScordite\t\t\t1.05 m3\t9,000.00 ISK
                Batch Compressed Veldspar\t3\tVeldspar\t\t\t0.45 m3\t
                Tritanium\t1,000\tMineral\t\t\t10 m3\t4,000.00 ISK
                Rifter\t\tFrigate\tShip\t\t2,500 m3
                """, CATALOG);

        assertEquals(List.of(new Stack(VELDSPAR, Form.RAW, 12_345), new Stack(SCORDITE, Form.COMPRESSED, 700),
                new Stack(VELDSPAR, Form.BATCH, 3)), pile.stacks());
        assertEquals(Map.of(34, 1_000L), pile.materials());
        assertEquals(List.of("Rifter"), pile.unknown());
    }

    @Test
    void stacksOfTheSameOreAreAddedTogether() {
        assertEquals(List.of(new Stack(VELDSPAR, Form.RAW, 350), new Stack(VELDSPAR, Form.COMPRESSED, 5)),
                stacks("Veldspar 100\nVeldspar 250\nCompressed Veldspar 5\n\nVeldspar 0"));
    }

    @Test
    void theNamesFromBeforeTheChangeStillWork() {
        assertEquals("Veldspar II-Grade", stacks("Concentrated Veldspar 100").getFirst().ore().name());
        Stack compressed = stacks("Compressed Concentrated Veldspar 100").getFirst();
        assertEquals("Compressed Veldspar II-Grade", compressed.name());
        assertEquals(62517, compressed.typeId());
    }

    @Test
    void aStackKnowsItsVolumeAndHowMuchRawOreItIs() {
        Stack batch = new Stack(VELDSPAR, Form.BATCH, 5);
        assertEquals("Batch Compressed Veldspar", batch.name());
        assertEquals(500, batch.rawUnits());
        assertEquals(0.5, batch.volume(), 1e-9);
        assertEquals(62568, batch.typeId());
        assertEquals(1.0, new Stack(VELDSPAR, Form.COMPRESSED, 1_000).volume(), 1e-9);
        assertEquals(100.0, new Stack(VELDSPAR, Form.RAW, 1_000).volume(), 1e-9);
    }

    @Test
    void manySpacesInARowAreReadAtOnce() {
        String spaces = " ".repeat(3_000);
        OrePile pile = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> OrePile.parse(
                "Compressed" + spaces + "Veldspar" + spaces + "150\nSomething" + spaces + "Else", CATALOG));

        assertEquals(List.of(new Stack(VELDSPAR, Form.COMPRESSED, 150)), pile.stacks());
        assertEquals(List.of("Something Else"), pile.unknown());
    }

    @Test
    void nothingTypedIsAnEmptyPile() {
        OrePile nothing = new OrePile(List.of(), Map.of(), List.of());
        assertEquals(nothing, OrePile.parse(null, CATALOG));
        assertEquals(nothing, OrePile.parse(" \n ", CATALOG));
        assertEquals(new OrePile(List.of(), Map.of(), List.of("500 Something Else")),
                OrePile.parse("500 Something Else", CATALOG));
    }
}
