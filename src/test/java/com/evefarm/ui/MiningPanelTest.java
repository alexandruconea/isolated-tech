package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.LocationCacheDao;
import com.evefarm.db.dao.MiningLedgerDao;
import com.evefarm.db.dao.PriceCacheDao;
import com.evefarm.db.dao.PriceCacheDao.AverageAdjusted;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.TypeCacheDao;
import com.evefarm.model.MiningEntry;
import com.evefarm.model.TypeInfo;
import com.evefarm.service.MiningService.Period;
import com.evefarm.service.MiningService.Valuation;
import com.evefarm.service.MiningStats.GroupBy;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JSpinner;
import javax.swing.JTable;
import java.awt.Rectangle;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MiningPanelTest {

    private static final long PILOT = 90_000_001L;
    private static final long BUKAH = 30_000_160L;
    private static final int VELDSPAR = 1230;
    private static final int SCORDITE = 1228;
    private static final LocalDate TODAY = LocalDate.now(ZoneOffset.UTC);

    private final AppContext appContext = SavedMarket.open(MiningPanelTest::save);
    private MiningPanel panel;

    private static void save(Database database) {
        new CharacterDao(database).upsert(PILOT, "Miner", List.of(), "owner");
        new LocationCacheDao(database).upsert(BUKAH, "Bukah", "solar_system", BUKAH);
        TypeCacheDao types = new TypeCacheDao(database);
        types.upsert(new TypeInfo(VELDSPAR, "Veldspar", "Veldspar", "Asteroid", 0.1), 462, 25);
        types.upsert(new TypeInfo(SCORDITE, "Scordite", "Scordite", "Asteroid", 0.15), 460, 25);
        types.upsert(new TypeInfo(34, "Tritanium", "Mineral", "Material", 0.01), 18, 4);
        types.upsert(new TypeInfo(35, "Pyerite", "Mineral", "Material", 0.01), 18, 4);
        new PriceCacheDao(database).replaceAll(Map.of(VELDSPAR, price(10), SCORDITE, price(20), 62516, price(12),
                34, price(4), 35, price(20)));
        new MiningLedgerDao(database).saveForCharacter(PILOT, List.of(
                new MiningEntry(TODAY.toString(), BUKAH, VELDSPAR, 1_000),
                new MiningEntry(TODAY.minusDays(1).toString(), BUKAH, SCORDITE, 200),
                new MiningEntry(TODAY.minusDays(100).toString(), BUKAH, VELDSPAR, 5_000)));
    }

    private static AverageAdjusted price(double price) {
        return new AverageAdjusted(price, price);
    }

    private void open() {
        panel = inTheWindow(() -> new MiningPanel(appContext.tableServices, appContext.settingsDao,
                appContext.miningService));
    }

    private JTable ledger() {
        return Parts.all(panel, JTable.class).getFirst();
    }

    private JTable statistics() {
        return Parts.all(panel, JTable.class).getLast();
    }

    private void untilWorth(String... values) throws Exception {
        Parts.until(() -> Parts.column(ledger(), "Value").equals(List.of(values)),
                () -> Parts.column(ledger(), "Value"));
    }

    private JComboBox<?> choiceOf(Object value) {
        return Parts.all(panel, JComboBox.class).stream()
                .filter(combo -> values(combo).contains(value)).findFirst().orElseThrow();
    }

    private static List<Object> values(JComboBox<?> combo) {
        return IntStream.range(0, combo.getItemCount()).<Object>mapToObj(combo::getItemAt).toList();
    }

    private void choose(Object value) {
        runInTheWindow(() -> choiceOf(value).setSelectedItem(value));
    }

    private JSpinner refiningYield() {
        return Parts.all(panel, JSpinner.class).getFirst();
    }

    @Test
    void theLastThirtyDaysAreValuedAsOreAndAddedUp() throws Exception {
        open();

        untilWorth("10,000.00", "4,000.00");
        assertEquals(List.of("Veldspar", "Scordite"), Parts.column(ledger(), "Ore"));
        assertTrue(Parts.texts(panel).containsAll(List.of("2 entries",
                "130.0 m3  ·  14,000.00 ISK  ·  2 days mined  ·  7,000.00 ISK per day")), Parts.texts(panel)::toString);
        assertEquals(List.of(TODAY.toString(), TODAY.minusDays(1).toString()), Parts.column(statistics(), "Group"));
        assertEquals(List.of("71.4%", "28.6%"), Parts.column(statistics(), "Share"));
        assertEquals(List.of("", ""), Parts.column(statistics(), "Quantity"));
    }

    @Test
    void aLongerTimeAndAnotherGroupAreRememberedForTheNextTime() throws Exception {
        open();
        untilWorth("10,000.00", "4,000.00");

        choose(Period.ALL);
        choose(GroupBy.ORE);

        untilWorth("10,000.00", "4,000.00", "50,000.00");
        assertEquals(List.of("Veldspar", "Scordite"), Parts.column(statistics(), "Group"));
        assertEquals(List.of("6,000", "200"), Parts.column(statistics(), "Quantity"));
        assertEquals(List.of("2", "1"), Parts.column(statistics(), "Days"));

        open();
        untilWorth("10,000.00", "4,000.00", "50,000.00");
        assertEquals(List.of("Veldspar", "Scordite"), Parts.column(statistics(), "Group"));
    }

    @Test
    void refinedMineralsUseYourYieldAndCanBeGroupedByMaterial() throws Exception {
        open();
        untilWorth("10,000.00", "4,000.00");
        assertFalse(refiningYield().isEnabled());
        assertFalse(values(choiceOf(GroupBy.DAY)).contains(GroupBy.MATERIAL));

        choose(Valuation.REFINED);
        runInTheWindow(() -> refiningYield().setValue(50.0));

        untilWorth("8,000.00", "2,800.00");
        assertTrue(refiningYield().isEnabled());
        assertEquals(List.of("Tritanium 2,000", "Tritanium 150, Pyerite 110"),
                Parts.column(ledger(), "Refined Into"));
        choose(GroupBy.MATERIAL);
        assertEquals(List.of("Tritanium", "Pyerite"), Parts.column(statistics(), "Group"));
        assertEquals(List.of("2,150", "110"), Parts.column(statistics(), "Quantity"));

        choose(Valuation.ORE);
        untilWorth("10,000.00", "4,000.00");
        assertEquals(GroupBy.ORE, choiceOf(GroupBy.DAY).getSelectedItem());
        assertFalse(values(choiceOf(GroupBy.DAY)).contains(GroupBy.MATERIAL));
        assertEquals("50.0", appContext.settingsDao.getOrDefault(SettingsDao.MINING_REFINE_RATE, ""));
    }

    @Test
    void pointingAtTheRefinedMaterialsShowsWhatEachIsWorth() throws Exception {
        appContext.settingsDao.set(SettingsDao.MINING_VALUATION, Valuation.REFINED.name());
        appContext.settingsDao.set(SettingsDao.MINING_REFINE_RATE, "50.0");
        open();
        untilWorth("8,000.00", "2,800.00");

        assertEquals("Tritanium: 150 = 600.00 ISK\nPyerite: 110 = 2,200.00 ISK", toolTip("Refined Into"));
        assertNull(toolTip("Ore"));
    }

    private String toolTip(String header) {
        return inTheWindow(() -> {
            JTable table = ledger();
            table.setSize(table.getPreferredSize());
            table.doLayout();
            int column = table.getColumnModel().getColumnIndex(IntStream.range(0, table.getColumnCount())
                    .filter(i -> header.equals(table.getColumnName(i)))
                    .mapToObj(i -> table.getColumnModel().getColumn(i).getIdentifier()).findFirst().orElseThrow());
            Rectangle cell = table.getCellRect(1, column, true);
            return table.getToolTipText(Mouse.moving(table, cell));
        });
    }
}
