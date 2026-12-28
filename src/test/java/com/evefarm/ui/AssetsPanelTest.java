package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.dao.AssetDao;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.CorporationDao;
import com.evefarm.db.dao.LocationCacheDao;
import com.evefarm.model.AssetEntry;
import com.evefarm.model.Corporation;
import com.evefarm.service.AssetService;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.DateUtil;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JTable;
import javax.swing.JTextField;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AssetsPanelTest {

    private static final long PILOT = 90_000_001L;
    private static final long CORPORATION = 98_000_001L;
    private static final long JITA = 60_003_760L;
    private static final long AMARR = 60_008_494L;

    private final AppContext appContext = SavedMarket.open(AssetsPanelTest::save);
    private AssetsPanel panel;

    private static AssetEntry asset(long itemId, int typeId, long quantity, long place, double price) {
        return new AssetEntry(itemId, typeId, quantity, place, "Hangar", false, false, null, null, price,
                price * quantity);
    }

    private static void save(Database database) {
        new CharacterDao(database).upsert(PILOT, "Hauler", List.of(), "owner");
        LocationCacheDao places = new LocationCacheDao(database);
        places.upsert(JITA, "Jita IV - Moon 4", "station", 30_000_142L);
        places.upsert(AMARR, "Amarr VIII (Oris)", "station", 30_002_187L);
        new AssetDao(database).replaceForCharacter(PILOT,
                List.of(asset(1, 34, 1_000, AMARR, 4), asset(2, SavedMarket.RIFTER, 2, JITA, 400_000)));
        CorporationDao corporations = new CorporationDao(database);
        corporations.saveCorporation(new Corporation(CORPORATION, "Haulers Inc", "HAUL"));
        corporations.replaceAssets(CORPORATION, List.of(asset(3, 34, 500, JITA, 4)));
        try (Statement statement = database.connection().createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO asset_archive(character_id, month, captured_at, item_id, type_id, quantity,
                                              location_id, unit_price, total_value)
                    VALUES (90000001, '2026-09', '2026-09-30T10:15:00Z', 1, 34, 10, 60008494, 5, 50)
                    """);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private void open(AssetService assets) {
        panel = inTheWindow(() -> new AssetsPanel(appContext.tableServices, assets, appContext.corporationService));
    }

    private List<String> below() {
        return Parts.texts(panel).stream().filter(text -> text.matches("(Total|in |Found|Couldn't).*")).toList();
    }

    private void untilBelow(String... texts) throws Exception {
        Parts.until(() -> below().equals(List.of(texts)), this::below);
    }

    private List<String> stations() {
        return inTheWindow(() -> ((AssetCards) Parts.all(panel, JTable.class).getFirst().getModel()).stations()
                .stream().map(station -> station.place().name() + " " + station.value()).toList());
    }

    private JComboBox<?> saved() {
        return Parts.all(panel, JComboBox.class).getLast();
    }

    private List<String> savedMonths() {
        return inTheWindow(() -> IntStream.range(0, saved().getItemCount())
                .mapToObj(i -> saved().getItemAt(i).toString()).toList());
    }

    @Test
    void whatYouAndYourCorporationOwnIsListedByStation() throws Exception {
        open(appContext.assetService);

        untilBelow("Total: 806,000.00 ISK", "in 2 locations");
        assertEquals(List.of("Jita IV - Moon 4 802000.0", "Amarr VIII (Oris) 4000.0"), stations());
    }

    @Test
    void aSearchSaysWhatWasFoundAndWhere() throws Exception {
        open(appContext.assetService);
        untilBelow("Total: 806,000.00 ISK", "in 2 locations");

        runInTheWindow(() -> Parts.all(panel, JTextField.class).getFirst().setText("Rifter"));

        untilBelow("Total: 806,000.00 ISK", "Found: 800,000.00 ISK in 1 location");
        assertEquals(List.of("Jita IV - Moon 4 800000.0"), stations());

        runInTheWindow(() -> Parts.all(panel, JTextField.class).getFirst().setText("nothing like this"));
        untilBelow("Total: 806,000.00 ISK");
    }

    @Test
    void theAssetsOfASavedMonthCanBeSeenAgain() throws Exception {
        open(appContext.assetService);
        untilBelow("Total: 806,000.00 ISK", "in 2 locations");
        List<String> months = savedMonths();
        assertEquals("Current assets", months.getFirst());
        assertEquals("September 2026 (saved " + DateUtil.formatIsoInstant("2026-09-30T10:15:00Z") + ")",
                months.getLast());

        runInTheWindow(() -> saved().setSelectedIndex(months.size() - 1));

        untilBelow("Total in September 2026: 50.00 ISK", "in 1 location");
        assertEquals(List.of("Amarr VIII (Oris) 50.0"), stations());
        assertEquals(months, savedMonths());
        assertEquals(months.getLast(), inTheWindow(() -> saved().getSelectedItem().toString()));

        runInTheWindow(() -> saved().setSelectedIndex(0));
        untilBelow("Total: 806,000.00 ISK", "in 2 locations");
    }

    @Test
    void youAreToldWhenTheAssetsCantBeRead() throws Exception {
        AssetService broken = mock(AssetService.class);
        when(broken.getArchivedMonths()).thenThrow(new IllegalStateException("the disk is gone"));

        try (LogLines log = new LogLines(BackgroundLoader.class.getName())) {
            open(broken);

            untilBelow("Couldn't load assets - see the log");
            assertEquals(List.of("WARNING: Failed to load assets"), log.all());
        }
    }
}
