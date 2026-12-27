package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.auth.OAuthConfig;
import com.evefarm.db.Database;
import com.evefarm.db.dao.AbyssalRunDao;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.ItemTypeDao;
import com.evefarm.db.dao.PriceCacheDao;
import com.evefarm.db.dao.PriceCacheDao.AverageAdjusted;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.AbyssFleet;
import com.evefarm.model.AbyssTier;
import com.evefarm.model.AbyssWeather;
import com.evefarm.model.AbyssalCargo;
import com.evefarm.model.AbyssalRun;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.ItemType;
import com.evefarm.service.AbyssTrackerService;
import com.evefarm.service.AbyssTrackerService.Event;
import com.evefarm.service.AbyssTrackerService.EventType;
import com.evefarm.service.AbyssTrackerService.Phase;
import com.evefarm.service.AbyssTrackerService.Status;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.base.UiColors;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AbyssTrackingTest {

    private static final long PILOT = 2_124_165_849L;
    private static final int DATABASE = 48_121;
    private static final String BEFORE = "Hammerhead II\t5\nNanite Repair Paste\t200";
    private static final String AFTER = "Hammerhead II\t4\nNanite Repair Paste\t180\nTriglavian Survey Database\t12\n"
            + "Unheard Of\t1";
    private static final String NONE_YET = "Before the run: none yet - in EVE open your cargo and press Ctrl+A, Ctrl+C";
    private static final String COPIED = "Before the run: 2 items, copied at \\d\\d:\\d\\d";
    private static final String WAITING_FOR_CARGO =
            "  ·  Waiting for the cargo after the run - copy it in EVE (Ctrl+A, Ctrl+C)";
    private static final Status WAITING = new Status(Phase.WAITING, PILOT, "Malpais Legate", AbyssFleet.CRUISER, null,
            "Waiting for Malpais Legate to enter the Abyss");

    private final AtomicReference<Status> status = new AtomicReference<>(
            new Status(Phase.STOPPED, null, null, null, null, null));
    private final AtomicReference<AbyssTrackerService.Listener> listener = new AtomicReference<>();
    private final AtomicReference<Consumer<String>> onCopied = new AtomicReference<>();
    private final List<String> told = new CopyOnWriteArrayList<>();
    private Database database;
    private AbyssTrackerService tracker;
    private CargoClipboardWatcher watcher;
    private AbyssalRun run;
    private AbyssPanel page;

    @BeforeEach
    void open() {
        AppContext context;
        try (MockedConstruction<AbyssTrackerService> trackers = mockConstruction(AbyssTrackerService.class,
                (service, call) -> {
                    when(service.status()).thenAnswer(asked -> status.get());
                    doAnswer(added -> {
                        listener.set(added.getArgument(0));
                        return null;
                    }).when(service).addListener(any());
                })) {
            context = SavedMarket.open(this::save);
            tracker = trackers.constructed().getFirst();
        }
        page = inTheWindow(() -> {
            try (MockedConstruction<CargoClipboardWatcher> watchers = mockConstruction(CargoClipboardWatcher.class,
                    (made, call) -> onCopied.set(consumer(call.arguments().getFirst())))) {
                AbyssPanel made = new AbyssPanel(context, (title, text) -> told.add(title + " - " + text));
                watcher = watchers.constructed().getFirst();
                return made;
            }
        });
    }

    private void save(Database opened) {
        database = opened;
        CharacterDao characters = new CharacterDao(opened);
        characters.upsert(PILOT, "Malpais Legate", List.of(OAuthConfig.LOCATION_SCOPE, OAuthConfig.SHIP_SCOPE), "a");
        characters.upsert(PILOT + 1, "Oana Kross", List.of(), "b");
        new ItemTypeDao(opened).replaceAll(List.of(new ItemType(2185, "Hammerhead II", false),
                new ItemType(28_668, "Nanite Repair Paste", false),
                new ItemType(DATABASE, "Triglavian Survey Database", false)));
        new PriceCacheDao(opened).replaceAll(Map.of(DATABASE, new AverageAdjusted(100_000.0, null)));
        run = new AbyssalRun(0, PILOT, "Malpais Legate", Instant.parse("2026-12-20T21:00:00Z"), 872,
                AbyssTier.RAGING, AbyssWeather.GAMMA, AbyssFleet.CRUISER, null, "Gila", true, 0, 200_000.0, null);
        run = run.withId(new AbyssalRunDao(opened).save(run, List.of()));
    }

    @SuppressWarnings("unchecked")
    private static Consumer<String> consumer(Object argument) {
        return (Consumer<String>) argument;
    }

    @AfterEach
    void stopTheClock() {
        BackgroundSaver.finish();
    }

    private void fire(EventType type, Status now, AbyssalRun finished) {
        status.set(now);
        listener.get().onEvent(new Event(type, now, finished));
        inTheWindow(() -> null);
    }

    private void copy(String text) {
        inTheWindow(() -> {
            onCopied.get().accept(text);
            return null;
        });
    }

    private MockedStatic<JOptionPane> messages() {
        return mockStatic(JOptionPane.class, call -> {
            told.add(call.getArgument(1));
            return null;
        });
    }

    private void press(String button) {
        inTheWindow(() -> {
            try (MockedStatic<JOptionPane> ignored = messages()) {
                Parts.button(page, button).doClick();
            }
            return null;
        });
    }

    private boolean says(String text) {
        return Parts.texts(page).stream().anyMatch(shown -> shown.matches(text));
    }

    private void waitFor(String text) throws Exception {
        Parts.until(() -> says(text), () -> Parts.texts(page));
    }

    private static String exactly(String text) {
        return "\\Q" + text + "\\E";
    }

    @SuppressWarnings("unchecked")
    private static <T> JComboBox<T> choiceOf(AbyssPanel page, T choice) {
        return Parts.all(page, JComboBox.class).stream().filter(combo -> choice.equals(combo.getItemAt(0)))
                .findFirst().orElseThrow();
    }

    private void choose(Object first, Object choice) {
        inTheWindow(() -> {
            choiceOf(page, first).setSelectedItem(choice);
            return null;
        });
    }

    private static Status inTheAbyssFor(int seconds, AbyssFleet fleet) {
        return new Status(Phase.IN_ABYSS, PILOT, "Malpais Legate", fleet, Instant.now().minusSeconds(seconds),
                "Malpais Legate entered the Abyss");
    }

    private String setting(String key) {
        BackgroundSaver.finish();
        return new SettingsDao(database).getOrDefault(key, "");
    }

    @Test
    void trackingStartsWithTheChosenFilamentAndStopsWhenAsked() throws Exception {
        waitFor(exactly("Start tracking, then take a filament in EVE. The timer starts when you enter the Abyss."));
        choose(AbyssTier.TRANQUIL, AbyssTier.RAGING);
        choose(AbyssWeather.DARK, AbyssWeather.GAMMA);
        choose(AbyssFleet.CRUISER, AbyssFleet.FRIGATES);
        press("Start Tracking");

        verify(tracker).changeFilament(AbyssTier.RAGING, AbyssWeather.GAMMA, AbyssFleet.FRIGATES);
        verify(tracker).start(argThat((EveCharacter tracked) -> tracked.characterId() == PILOT),
                eq(AbyssTier.RAGING), eq(AbyssWeather.GAMMA), eq(AbyssFleet.FRIGATES));
        assertEquals(List.of("RAGING", "GAMMA", "FRIGATES"), List.of(setting(SettingsDao.ABYSS_TIER),
                setting(SettingsDao.ABYSS_WEATHER), setting(SettingsDao.ABYSS_FLEET)));

        fire(EventType.STARTED, WAITING, null);
        waitFor(exactly("Waiting for Malpais Legate to enter the Abyss"));
        assertFalse(Parts.all(page, CharacterCombo.class).getFirst().isEnabled());
        verify(watcher).start();

        press("Stop Tracking");
        verify(tracker).stop();
        fire(EventType.STOPPED, new Status(Phase.STOPPED, PILOT, "Malpais Legate", null, null, "Tracking stopped"),
                null);
        waitFor("Tracking stopped");
        assertTrue(Parts.all(page, CharacterCombo.class).getFirst().isEnabled());
        verify(watcher).stop();
        assertEquals(List.of(), told);
    }

    @Test
    void trackingThatStopsByItselfIsSaid() {
        fire(EventType.STARTED, WAITING, null);

        fire(EventType.STOPPED, new Status(Phase.STOPPED, PILOT, "Malpais Legate", null, null,
                "Tracking stopped after 60 minutes without a run"), null);

        assertEquals(List.of("Abyss tracking stopped - Tracking stopped after 60 minutes without a run"), told);
        assertEquals("Start Tracking", Parts.button(page, "Start Tracking").getText());
    }

    @Test
    void aCharacterThatDoesNotShareItsLocationHasToLogInAgain() throws Exception {
        inTheWindow(() -> {
            Parts.all(page, CharacterCombo.class).getFirst().setSelectedItem("Oana Kross");
            return null;
        });
        waitFor(exactly("Oana Kross has to log in again (File > Characters) before tracking."));

        press("Start Tracking");

        assertEquals(1, told.size());
        assertTrue(told.getFirst().startsWith("Oana Kross has to log in again so Isolated Tech may read its location"));
        verify(tracker, never()).start(any(), any(), any(), any());
    }

    @Test
    void trackingThatCannotStartIsSaid() {
        doThrow(new IllegalStateException("no tracking today")).when(tracker).start(any(), any(), any(), any());

        try (LogLines ignored = new LogLines("com.evefarm.ui")) {
            press("Start Tracking");
        }

        assertEquals(List.of("no tracking today"), told);
    }

    @Test
    void theTimeSpentInTheAbyssIsShownAndTheShipSaysTheFleet() throws Exception {
        waitFor("--:--");
        fire(EventType.STARTED, WAITING, null);

        fire(EventType.ENTERED_ABYSS, inTheAbyssFor(61, AbyssFleet.DESTROYERS), null);

        waitFor("01:0\\d   \\(18:5\\d left\\)");
        assertEquals(AbyssFleet.DESTROYERS, inTheWindow(() -> choiceOf(page, AbyssFleet.CRUISER).getSelectedItem()));
        assertEquals(List.of("Entered the Abyss - Malpais Legate entered the Abyss. The 20 minute timer is running."),
                told);

        fire(EventType.PROBLEM, inTheAbyssFor(16 * 60 + 1, AbyssFleet.DESTROYERS), null);
        waitFor("16:0\\d   \\(03:5\\d left\\)");
        JLabel timer = Parts.all(page, JLabel.class).stream().filter(label -> label.getText().startsWith("16:0"))
                .findFirst().orElseThrow();
        assertEquals(UiColors.danger(), timer.getForeground());
    }

    @Test
    void whatIsCopiedBeforeARunIsItsCargoBefore() throws Exception {
        waitFor(exactly(NONE_YET));
        copy(BEFORE);
        fire(EventType.STARTED, WAITING, null);
        waitFor(exactly(NONE_YET));

        copy("a chat message");
        copy(BEFORE);

        waitFor(COPIED);
        assertEquals(BEFORE, setting(SettingsDao.ABYSS_CARGO_PREFIX + PILOT));
    }

    @Test
    void theLootIsCountedFromWhatIsCopiedAfterTheRun() throws Exception {
        fire(EventType.STARTED, WAITING, null);
        copy(BEFORE);
        waitFor(COPIED);
        fire(EventType.ENTERED_ABYSS, inTheAbyssFor(1, AbyssFleet.CRUISER), null);
        told.clear();

        fire(EventType.LEFT_ABYSS, WAITING, run);
        waitFor(COPIED + exactly(WAITING_FOR_CARGO));
        copy(AFTER);

        waitFor("Before the run: 4 items, copied at \\d\\d:\\d\\d  ·  Loot of the last run: 1.2M ISK "
                + "\\(1 items not recognised\\)");
        assertEquals(List.of("Abyss run saved - Malpais Legate left the Abyss after 14:32. Copy your cargo in EVE "
                        + "(Ctrl+A, Ctrl+C) to count the loot.",
                "Abyss loot counted - Malpais Legate: 1.2M ISK of loot, profit 1M ISK."), told);
        AbyssalRunDao runs = new AbyssalRunDao(database);
        assertEquals(1_200_000, runs.find(run.id()).orElseThrow().lootValue());
        assertEquals(new AbyssalCargo(BEFORE, AFTER), runs.findCargo(run.id()).orElseThrow());
    }

    @Test
    void whatIsCopiedInTheAbyssIsTheCargoAfterTheRun() throws Exception {
        new AbyssalRunDao(database).ignoreItems(Map.of(DATABASE, "Triglavian Survey Database"));
        fire(EventType.STARTED, WAITING, null);
        fire(EventType.ENTERED_ABYSS, inTheAbyssFor(1, AbyssFleet.CRUISER), null);
        copy("Triglavian Survey Database\t12");
        waitFor(exactly(NONE_YET + "  ·  Cargo copied in the Abyss - it counts as the cargo after the run"));

        fire(EventType.LEFT_ABYSS, WAITING, run);

        waitFor("Before the run: 1 item, copied at \\d\\d:\\d\\d  ·  Loot of the last run: 0 ISK, 1 ignored items "
                + "left out");
    }

    @Test
    void lootThatCannotBeSavedIsSaid() throws Exception {
        database.transaction("Failed to break the runs", connection -> {
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TRIGGER full BEFORE UPDATE ON abyssal_run "
                        + "BEGIN SELECT RAISE(ABORT, 'the disk is full'); END");
            }
        });
        try (LogLines ignored = new LogLines("com.evefarm.ui")) {
            fire(EventType.STARTED, WAITING, null);
            fire(EventType.LEFT_ABYSS, WAITING, run);
            copy(AFTER);

            waitFor(".*  ·  Couldn't count the loot - edit the run to paste the cargo");
        }
    }

    @Test
    void theRunWindowOpensAfterARunAndGetsTheCargo() throws Exception {
        press("Open the run window after each run");
        assertEquals("true", setting(SettingsDao.ABYSS_LOOT_PROMPT));
        fire(EventType.STARTED, WAITING, null);
        MockedConstruction<AbyssRunDialog> windows = inTheWindow(() -> mockConstruction(AbyssRunDialog.class,
                (window, call) -> {
                    when(window.isDisplayable()).thenReturn(true);
                    when(window.runId()).thenReturn(run.id());
                }));

        fire(EventType.LEFT_ABYSS, WAITING, run);
        copy(AFTER);
        waitFor("Before the run: 4 items, copied at \\d\\d:\\d\\d  ·  Cargo after the run copied into the run window");
        fire(EventType.LEFT_ABYSS, WAITING, run);

        assertEquals(1, windows.constructed().size());
        verify(windows.constructed().getFirst()).setVisible(true);
        verify(windows.constructed().getFirst()).setCargoAfter(AFTER);
        inTheWindow(() -> {
            windows.close();
            return null;
        });
    }

    @Test
    void aLostShipIsSaid() {
        AbyssalRun lost = new AbyssalRun(run.id(), PILOT, "Malpais Legate", run.startedAt(), 1200, null, null, null,
                null, "Gila", false, 0, null, null);

        fire(EventType.LEFT_ABYSS, WAITING, lost);

        assertEquals(List.of("Abyss run saved - ship lost - Malpais Legate left the Abyss after 20:00. Copy your cargo "
                + "in EVE (Ctrl+A, Ctrl+C) to count the loot."), told);
    }

    private void paste(String clipboard) {
        inTheWindow(() -> {
            try (MockedStatic<CargoClipboardWatcher> ignored = mockStatic(CargoClipboardWatcher.class,
                    call -> clipboard)) {
                Parts.button(page, "Paste Cargo Before").doClick();
            }
            return null;
        });
    }

    @Test
    void theCargoBeforeIsPastedFromTheClipboard() throws Exception {
        paste(BEFORE);

        waitFor(COPIED);
        verify(watcher).markSeen(BEFORE);
        assertEquals(BEFORE, setting(SettingsDao.ABYSS_CARGO_PREFIX + PILOT));
    }

    @Test
    void aClipboardWithoutEveItemsIsSaid() throws Exception {
        MockedStatic<JOptionPane> messages = inTheWindow(this::messages);

        paste(null);
        assertEquals(1, told.size());
        paste("a chat message");
        Parts.until(() -> told.size() == 2, () -> told);

        inTheWindow(() -> {
            messages.close();
            return null;
        });
        assertTrue(told.stream().allMatch(text -> text.startsWith("The clipboard doesn't hold any EVE items.")));
        waitFor(exactly(NONE_YET));
    }
}
