package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.BusyDatabase;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.esi.LoyaltyApi;
import com.evefarm.model.AbyssFleet;
import com.evefarm.model.AbyssTier;
import com.evefarm.model.AbyssWeather;
import com.evefarm.model.AbyssalLoot;
import com.evefarm.model.AbyssalRun;
import com.evefarm.service.AbyssLootService;
import com.evefarm.service.AbyssRunService.Details;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.stubbing.Answer;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class AbyssRunDialogTest {

    private static final long PILOT = 2124165849L;
    private static final AbyssalLoot LOOT = new AbyssalLoot(48121, "Triglavian Survey Database", 12, 100_000.0);

    private final Database database = new Database(":memory:");

    private AppContext context(Answer<AbyssLootService.LootResult> counting) {
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(PILOT, "Malpais Legate", List.of(), "owner");
        try (MockedConstruction<EsiHttpClient> ignoredClient = mockConstruction(EsiHttpClient.class);
             MockedConstruction<LoyaltyApi> ignoredApi = mockConstruction(LoyaltyApi.class);
             MockedConstruction<AbyssLootService> ignoredLoot = mockConstruction(AbyssLootService.class,
                     (service, call) -> when(service.calculate(anyString(), anyString())).thenAnswer(counting))) {
            return new AppContext(database);
        }
    }

    private static AbyssRunDialog open(AppContext context, AbyssalRun run) {
        return new AbyssRunDialog(null, context, run,
                run == null ? Details.OF_A_NEW_RUN : context.abyssRunService.details(run), () -> {
        });
    }

    private static void waitUntilClosed(AbyssRunDialog dialog) throws Exception {
        waitUntil(dialog, window -> !window.isDisplayable());
    }

    private static AbyssRunDialog openAndSave(AppContext context, AbyssalRun run, String cargoAfter) throws Exception {
        AtomicReference<AbyssRunDialog> dialog = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            dialog.set(open(context, run));
            if (cargoAfter != null) {
                dialog.get().setCargoAfter(cargoAfter);
            }
            saveButton(dialog.get()).doClick();
        });
        return dialog.get();
    }

    private static JButton saveButton(AbyssRunDialog dialog) {
        return dialog.getRootPane().getDefaultButton();
    }

    private static void waitUntil(AbyssRunDialog dialog, Predicate<AbyssRunDialog> state) throws Exception {
        AtomicBoolean reached = new AtomicBoolean();
        Instant deadline = Instant.now().plusSeconds(10);
        while (!reached.get() && Instant.now().isBefore(deadline)) {
            Thread.sleep(5);
            SwingUtilities.invokeAndWait(() -> reached.set(state.test(dialog)));
        }
        assertTrue(reached.get(), "nothing happened for 10 seconds");
    }

    @Test
    void savingRightAfterPastingTheCargoWaitsForItsLoot() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        CountDownLatch priced = new CountDownLatch(1);
        AppContext context = context(call -> {
            assertTrue(priced.await(10, TimeUnit.SECONDS));
            return new AbyssLootService.LootResult(List.of(LOOT), List.of(), List.of());
        });

        AbyssRunDialog dialog = openAndSave(context, null, "Triglavian Survey Database\t12");

        assertEquals(List.of(), context.abyssRunService.runs(), "the loot isn't counted yet");
        priced.countDown();
        waitUntilClosed(dialog);
        AbyssalRun saved = context.abyssRunService.runs().getFirst();
        assertEquals(1_200_000, saved.lootValue());
        assertEquals(List.of(LOOT), context.abyssRunService.details(saved).loot());
    }

    @Test
    void aRunWhoseLootCannotBePricedIsNotSavedByItself() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        AppContext context = context(call -> {
            throw new IllegalStateException("no prices");
        });
        Logger log = Logger.getLogger(BackgroundLoader.class.getName());
        log.setLevel(Level.OFF);
        try {
            AbyssRunDialog dialog = openAndSave(context, null, "Triglavian Survey Database\t12");
            waitUntil(dialog, window -> saveButton(window).isEnabled());
            assertEquals(List.of(), context.abyssRunService.runs());

            SwingUtilities.invokeAndWait(() -> saveButton(dialog).doClick());

            waitUntilClosed(dialog);
            assertEquals(1, context.abyssRunService.runs().size(), "the second click saves it as it is");
        } finally {
            log.setLevel(null);
        }
    }

    @Test
    void aFilamentCostTypedByHandIsKeptAlsoWhileItsPriceIsLookedUp() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        CountDownLatch priced = new CountDownLatch(1);
        AppContext context = context(call -> null);
        when(context.abyssLootService.filamentCost(any(), any(), any())).thenAnswer(call -> {
            assertTrue(priced.await(10, TimeUnit.SECONDS));
            return 9_000_000.0;
        });
        AbyssRunDialog dialog = inTheWindow(() -> {
            AbyssRunDialog opened = open(context, null);
            fieldAfter(opened.getContentPane(), "Filament cost:").setText("5,000,000");
            saveButton(opened).doClick();
            return opened;
        });

        waitUntilClosed(dialog);

        assertEquals(5_000_000.0, context.abyssRunService.runs().getFirst().filamentCost());
        priced.countDown();
    }

    @Test
    void theWindowDoesNotWaitWhileTheRunIsSavedAndSavesItOnce() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        AppContext context = context(call -> null);
        when(context.abyssLootService.filamentCost(any(), any(), any())).thenReturn(9_000_000.0);
        AbyssRunDialog dialog = inTheWindow(() -> open(context, null));
        waitUntil(dialog, window -> !fieldAfter(window.getContentPane(), "Filament cost:").getText().isEmpty());

        try (BusyDatabase ignored = new BusyDatabase(database)) {
            inTheWindow(() -> {
                saveButton(dialog).doClick();
                assertFalse(saveButton(dialog).isEnabled());
                dialog.setCargoAfter(" ");
                return null;
            });
            Thread.sleep(500);
            assertFalse(inTheWindow(saveButton(dialog)::isEnabled), "it is still being saved");
            assertTrue(dialog.isDisplayable());
        }

        waitUntilClosed(dialog);
        assertEquals(1, context.abyssRunService.runs().size());
    }

    @Test
    void aRunThatCannotBeSavedStaysOpen() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        AppContext context = context(call -> null);
        List<Object> told = new CopyOnWriteArrayList<>();
        AbyssRunDialog dialog = inTheWindow(() -> open(context, null));
        AtomicReference<MockedStatic<JOptionPane>> messages = new AtomicReference<>();
        try (LogLines ignored = new LogLines(BackgroundSaver.class.getName())) {
            inTheWindow(() -> {
                messages.set(mockStatic(JOptionPane.class, call -> told.add(call.getArgument(1))));
                fieldAfter(dialog.getContentPane(), "Filament cost:").setText("5,000,000");
                database.close();
                saveButton(dialog).doClick();
                return null;
            });
            waitUntil(dialog, window -> !told.isEmpty());

            assertEquals(List.of("Couldn't save the run: Failed to save the Abyssal run"), told);
            assertTrue(inTheWindow(() -> dialog.isDisplayable() && saveButton(dialog).isEnabled()));
        } finally {
            inTheWindow(() -> {
                messages.get().close();
                dialog.dispose();
                return null;
            });
        }
    }

    private static JTextField fieldAfter(Container parent, String label) {
        Component[] children = parent.getComponents();
        for (int i = 0; i < children.length; i++) {
            if (children[i] instanceof JLabel text && label.equals(text.getText())) {
                return (JTextField) children[i + 1];
            }
            JTextField inside = children[i] instanceof Container container ? fieldAfter(container, label) : null;
            if (inside != null) {
                return inside;
            }
        }
        return null;
    }

    @Test
    void savingARunThatWasOnlyOpenedKeepsItsLoot() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        AppContext context = context(call -> null);
        context.abyssRunService.save(new AbyssalRun(0, PILOT, "Malpais Legate",
                Instant.parse("2026-10-02T21:00:00Z"), 872, AbyssTier.CHAOTIC, AbyssWeather.DARK, AbyssFleet.CRUISER,
                null, "Gila", true, 1_200_000, null, null), List.of(LOOT), null, false);
        AbyssalRun saved = context.abyssRunService.runs().getFirst();

        waitUntilClosed(openAndSave(context, saved, null));

        assertEquals(List.of(LOOT), context.abyssRunService.details(saved).loot());
    }

    @Test
    void theRunTimeIsReadAsMinutesAndSeconds() {
        assertEquals(872, AbyssRunDialog.parseDuration("14:32"));
        assertEquals(3_723, AbyssRunDialog.parseDuration("1:02:03"));
        assertEquals(900, AbyssRunDialog.parseDuration("15"));
        assertNull(AbyssRunDialog.parseDuration(""));
        assertNull(AbyssRunDialog.parseDuration("fourteen"));
        assertNull(AbyssRunDialog.parseDuration("1:2:3:4"));
    }

    @Test
    void iskAmountsAcceptSeparatorsAndTheIskSuffix() {
        assertEquals(12_500_000.0, AbyssRunDialog.parseIsk("12,500,000.00 ISK"));
        assertEquals(9_500.5, AbyssRunDialog.parseIsk(" 9 500.5 "));
        assertNull(AbyssRunDialog.parseIsk("-5"));
        assertNull(AbyssRunDialog.parseIsk("lots"));
        assertNull(AbyssRunDialog.parseIsk(""));
    }

    @Test
    void aCommaMayStandForTheDecimalPoint() {
        assertEquals(12_500_000.0, AbyssRunDialog.parseIsk("12,5m"));
        assertEquals(9_500.5, AbyssRunDialog.parseIsk("9.500,50"));
        assertEquals(9_500.5, AbyssRunDialog.parseIsk("9500,5 ISK"));
        assertEquals(0.0, AbyssRunDialog.parseIsk("0,00"));
    }

    @Test
    void runTimesAreShownAsMinutesAndSeconds() {
        assertEquals("14:32", AbyssRunsTableModel.formatDuration(872));
        assertEquals("05:07", AbyssRunsTableModel.formatDuration(307));
        assertEquals("1:02:03", AbyssRunsTableModel.formatDuration(3_723));
        assertEquals("", AbyssRunsTableModel.formatDuration((Integer) null));
    }
}
