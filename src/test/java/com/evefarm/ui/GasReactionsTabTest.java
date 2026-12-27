package com.evefarm.ui;

import com.evefarm.model.SolarSystem;
import com.evefarm.service.GasReactionService.Ingredient;
import com.evefarm.service.GasReactionService.Reactions;
import com.evefarm.service.GasReactionService.Row;
import com.evefarm.service.GasReactionService.Site;
import com.evefarm.service.IndustryCalculator.Facility;
import com.evefarm.service.IndustryCalculator.Security;
import com.evefarm.service.IndustryCalculator.Structure;
import com.evefarm.service.OreValues.Sale;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import javax.swing.JTable;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GasReactionsTabTest {

    @Test
    void theSiteOfTheCalculatorIsNamed() {
        assertEquals("The job fees are those of an Athanor in Tama, as set in Industry > Calculator.",
                GasReactionsTab.describe(new Site(new SolarSystem(1, "Tama", 0.3, "The Citadel"),
                        new Facility(Structure.ATHANOR, List.of(), Security.LOW, 0), 0.02, Map.of())));
        assertEquals("The job fees are those of a Tatara in Tama, as set in Industry > Calculator.",
                GasReactionsTab.describe(new Site(new SolarSystem(1, "Tama", 0.3, "The Citadel"),
                        new Facility(Structure.TATARA, List.of(), Security.LOW, 0), 0.02, Map.of())));
        assertEquals("Reactions only run in low-sec and null-sec: choose your system in Industry > Calculator. "
                + "Until then the job fees count without its cost index.",
                GasReactionsTab.describe(Reactions.NONE.site()));
    }

    private static Row row(Sale gasSold) {
        return new Row(30309, "Graphene Nanoribbons", List.of(new Ingredient(30370, "Fullerite-C50", 97.5)),
                List.of(new Ingredient(4247, "Nitrogen Fuel Block", 5)), Duration.ofHours(3), 10.256, 1_230.9,
                new Sale(54_000.0, null), 4_500.0, 420, gasSold, 2_000, 123_456.0);
    }

    @Test
    void aRowSaysWhatOneRunNeedsAndWhatIsLeft() {
        GasReactionsTableModel model = new GasReactionsTableModel();
        model.setRows(List.of(row(new Sale(12_600.0, null)), row(new Sale(null, null))));
        JTable table = new JTable(model);

        assertEquals("97.5 Fullerite-C50", Parts.column(table, "Gas").getFirst());
        assertEquals("5 Nitrogen Fuel Block", Parts.column(table, "Also Needs").getFirst());
        assertEquals("10.26", Parts.column(table, "Runs").getFirst());
        assertEquals("1,230", Parts.column(table, "Makes").getFirst(), "a run that isn't finished makes nothing");
        assertEquals("4,920", Parts.column(table, "Costs").getFirst());
        assertEquals("49,080", Parts.column(table, "Reacted").getFirst());
        assertEquals(List.of("36,480", ""), Parts.column(table, "Difference"));
        assertEquals(List.of("+289.5%", ""), Parts.column(table, "Difference (%)"));
        assertEquals("24.54", Parts.column(table, "ISK/m3").getFirst());
        assertEquals("123,456", Parts.column(table, "Sold per Day").getFirst());
    }
}
