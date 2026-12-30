package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JPanel;
import javax.swing.JSplitPane;

import static com.evefarm.ui.scale.ScaledLook.scale;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(ScaledLook.class)
class DividerMemoryTest {

    private static final String KEY = "divider";

    private Database database;
    private SettingsDao settings;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    private JSplitPane opened() {
        return opened(800, 0);
    }

    private JSplitPane opened(int width, double weight) {
        return opened(new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JPanel(), new JPanel()), width, weight);
    }

    private JSplitPane opened(JSplitPane split, int width, double weight) {
        runInTheWindow(() -> {
            split.setResizeWeight(weight);
            DividerMemory.install(split, settings, KEY, 200);
            split.setSize(width, 300);
        });
        runInTheWindow(() -> {
        });
        return split;
    }

    private void leave(JSplitPane split, int place) throws Exception {
        runInTheWindow(() -> split.setDividerLocation(place));
        Parts.until(() -> settings.getInt(KEY, 0) == Scale.kept(place)
                && settings.getInt(KEY + "_length", 0) == Scale.kept(split.getWidth()), () -> settings.get(KEY));
    }

    @Test
    void aDividerLeftAtOneScaleIsAtTheSamePlaceAtAnother() throws Exception {
        scale(150);
        JSplitPane split = opened();
        assertEquals(300, split.getDividerLocation());

        leave(split, 450);
        assertEquals(450, opened().getDividerLocation());
        scale(100);
        assertEquals(300, opened().getDividerLocation());
    }

    @Test
    void inALargerAppBothSidesOfAPageOpenedAnewHaveTheirPart() throws Exception {
        leave(opened(3_000, 0.45), 1_350);

        scale(200);
        JSplitPane split = opened(3_000, 0.45);
        assertEquals(1_350, split.getDividerLocation());
        leave(split, 2_000);
        assertEquals(2_000, opened(3_000, 0.45).getDividerLocation(), "the user dragged it there");
    }

    @Test
    void aPlaceSavedByAnOlderVersionIsTakenAsOneOfTheSameWindow() {
        settings.set(KEY, "1350");
        assertEquals(1_350, opened(3_000, 0.45).getDividerLocation());

        scale(200);
        assertEquals(1_350, opened(3_000, 0.45).getDividerLocation());
        settings.set(KEY, "500");
        assertEquals(1_000, opened(3_000, 0.45).getDividerLocation());
    }

    @Test
    void aSavedPlaceDoesNotCreepAwayWhereTheScaleRoundsIt() throws Exception {
        scale(125);
        leave(opened(2_797, 0.45), 1_800);

        assertEquals(1_800, opened(2_797, 0.45).getDividerLocation());
    }

    @Test
    void theOneBetweenTopAndBottomHasItsPartOfTheHeight() {
        settings.set(KEY, "200");
        scale(200);

        JSplitPane split = opened(new JSplitPane(JSplitPane.VERTICAL_SPLIT), 1_000, 0.5);
        assertEquals(150, split.getDividerLocation());
    }
}
