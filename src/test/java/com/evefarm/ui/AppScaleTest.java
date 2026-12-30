package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.scale.LargeScreen;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.ScaledLook;
import com.evefarm.ui.scale.Screens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.swing.JDialog;
import javax.swing.JPanel;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.stream.Stream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static java.awt.event.InputEvent.CTRL_DOWN_MASK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

@ExtendWith(ScaledLook.class)
class AppScaleTest {

    private SettingsDao settings;
    private AppScale scale;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        scale = new AppScale(settings);
    }

    private static List<Rectangle> screens(String sizes) {
        return Stream.of(sizes.split(" ")).map(size -> size.split("x"))
                .map(size -> new Rectangle(Integer.parseInt(size[0]), Integer.parseInt(size[1]))).toList();
    }

    @ParameterizedTest
    @CsvSource({"800x600, 1, 100", "1366x728, 1, 100 110", "1920x1040, 1, 100 110 125 150",
            "2560x1400, 1, 100 110 125 150 175 200", "2560x1400, 1.25, 100 110 125 150",
            "1366x728 1920x1040, 1, 100 110 125 150"})
    void onlyTheScalesThatFitAScreenCanBeChosen(String sizes, double withoutScale, String wanted) {
        assertEquals(wanted, String.join(" ", AppScale.choices(screens(sizes), withoutScale).stream()
                .map(String::valueOf).toList()));
    }

    @ParameterizedTest
    @CsvSource({"150, 150", "200, 150", "130, 125", "100, 100", "0, 100", "-5, 100"})
    void aScaleThatIsTooLargeNowBecomesTheLargestThatFits(int wanted, int chosen) {
        assertEquals(chosen, AppScale.largestUpTo(wanted, List.of(100, 110, 125, 150)));
    }

    private int started() {
        return LargeScreen.with(() -> {
            AppScale.start(settings);
            return AppScale.current();
        });
    }

    @Test
    void theAppStartsAtTheScaleThatWasChosen() {
        assertEquals(100, started());

        settings.set(SettingsDao.APP_SCALE, "110");
        assertEquals(110, started());
        assertEquals(1.1, Scale.factor(), 1e-6);

        settings.set(SettingsDao.APP_SCALE, "1000");
        assertEquals(200, started());
    }

    @Test
    void aWindowThatOpensLargerThanTheScreenIsMadeToFit() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        JDialog dialog = inTheWindow(JDialog::new);
        Rectangle screen = Screens.of(dialog);
        runInTheWindow(() -> dialog.setBounds(screen.x + 50, screen.y + 50, screen.width + 300, 200));

        Rectangle opened = inTheWindow(() -> {
            AppScale.happened(new WindowEvent(dialog, WindowEvent.WINDOW_OPENED));
            return dialog.getBounds();
        });
        assertEquals(new Rectangle(screen.x, screen.y + 50, screen.width, 200), opened);
        runInTheWindow(dialog::dispose);
    }

    private boolean pressed(int code, int held) {
        return LargeScreen.with(() -> scale.pressed(new KeyEvent(new JPanel(), KeyEvent.KEY_PRESSED, 0, held, code,
                KeyEvent.CHAR_UNDEFINED)));
    }

    private String saved() {
        return settings.get(SettingsDao.APP_SCALE).orElse(null);
    }

    @Test
    void theKeysChangeTheScaleOneStepAtATime() {
        assertTrue(pressed(KeyEvent.VK_MINUS, CTRL_DOWN_MASK));
        assertNull(saved(), "100% is the smallest");

        assertTrue(pressed(KeyEvent.VK_EQUALS, CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));
        assertEquals(110, AppScale.current());
        assertTrue(pressed(KeyEvent.VK_ADD, CTRL_DOWN_MASK));
        assertEquals("125", saved());
        assertTrue(pressed(KeyEvent.VK_SUBTRACT, CTRL_DOWN_MASK));
        assertEquals("110", saved());
        assertTrue(pressed(KeyEvent.VK_PLUS, CTRL_DOWN_MASK));
        assertTrue(pressed(KeyEvent.VK_0, CTRL_DOWN_MASK));
        assertEquals("100", saved());

        for (int percent : new int[] {110, 125, 150, 175, 200, 200}) {
            assertTrue(pressed(KeyEvent.VK_PLUS, CTRL_DOWN_MASK));
            assertEquals(percent, AppScale.current());
        }
    }

    @Test
    void otherKeysAndThoseAlreadyUsedChangeNothing() {
        assertFalse(pressed(KeyEvent.VK_PLUS, 0));
        assertFalse(pressed(KeyEvent.VK_PLUS, CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK));
        assertFalse(pressed(KeyEvent.VK_0, CTRL_DOWN_MASK | InputEvent.ALT_GRAPH_DOWN_MASK));
        KeyEvent used = new KeyEvent(new JPanel(), KeyEvent.KEY_PRESSED, 0, CTRL_DOWN_MASK, KeyEvent.VK_PLUS, '+');
        used.consume();
        assertFalse(scale.pressed(used));
        assertEquals(100, AppScale.current());
        assertNull(saved());
    }
}
