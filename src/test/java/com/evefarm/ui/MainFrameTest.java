package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.service.AlertService;
import com.evefarm.service.BeltKillMilestoneService;
import com.evefarm.service.NotificationService;
import com.evefarm.service.NotificationService.Notification;
import com.evefarm.service.SchedulerService;
import com.evefarm.service.VoiceService;
import com.evefarm.ui.base.Answers;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.AppInfo;
import com.evefarm.util.AppPaths;
import com.evefarm.util.Browser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.ScopedMock;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.WindowConstants;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.Consumer;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MainFrameTest {

    private static final List<Class<? extends JDialog>> WINDOWS = List.of(CharactersDialog.class,
            UpdateDialog.class, SettingsDialog.class, AlertsDialog.class, TabVisibilityDialog.class);

    @TempDir
    private Path gamelogs;

    private final List<ScopedMock> mocks = new ArrayList<>();
    private final List<String> opened = new ArrayList<>();
    private AppContext appContext;
    private MainFrame frame;
    private MainTray tray;
    private DataUpdater updater;
    private BackupRestoreFlow backups;
    private int closing;

    private void open(Consumer<Database> alsoSave) {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (MockedConstruction<NotificationService> ignoredEve = mockConstruction(NotificationService.class);
             MockedConstruction<AlertService> ignoredAlerts = mockConstruction(AlertService.class);
             MockedConstruction<SchedulerService> ignoredWork = mockConstruction(SchedulerService.class);
             MockedConstruction<VoiceService> ignoredVoice = mockConstruction(VoiceService.class);
             MockedConstruction<BeltKillMilestoneService> ignoredKills = mockConstruction(
                     BeltKillMilestoneService.class, (milestones, how) -> when(milestones.checkForNewMilestone())
                             .thenReturn(OptionalLong.of(2_000), OptionalLong.empty()))) {
            appContext = SavedMarket.open(database -> {
                new SettingsDao(database).set(SettingsDao.GAMELOG_DIRECTORY, gamelogs.toString());
                alsoSave.accept(database);
            });
        }
        runInTheWindow(this::openFrame);
    }

    private void open() {
        open(MainFrameTest::saveCharacter);
    }

    private static void saveCharacter(Database database) {
        new CharacterDao(database).upsert(90_000_001L, "Hauler", List.of(), "owner");
    }

    private void openFrame() {
        WINDOWS.forEach(window -> mocks.add(mockConstruction(window, (dialog, how) ->
                doAnswer(call -> opened.add(window.getSimpleName())).when(dialog)
                        .setVisible(true))));
        mocks.add(mockConstruction(MainTray.class, (made, how) -> tray = made));
        mocks.add(mockConstruction(BackupRestoreFlow.class, (made, how) -> backups = made));
        mocks.add(mockConstruction(DataUpdater.class, (made, how) -> {
            updater = made;
            when(made.status(any())).thenReturn("");
        }));
        frame = new MainFrame(appContext);
        closing = frame.getDefaultCloseOperation();
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    }

    @AfterEach
    void close() {
        runInTheWindow(() -> {
            if (frame != null) {
                frame.dispose();
            }
            mocks.forEach(ScopedMock::close);
        });
    }

    private void choose(String menu, String item) {
        runInTheWindow(() -> item(menu, item).doClick());
    }

    private JMenuItem item(String menu, String item) {
        return Arrays.stream(Parts.all(frame.getRootPane(), JMenu.class).stream()
                        .filter(shown -> menu.equals(shown.getText())).findFirst().orElseThrow().getMenuComponents())
                .filter(JMenuItem.class::isInstance).map(JMenuItem.class::cast)
                .filter(shown -> item.equals(shown.getText())).findFirst().orElseThrow();
    }

    private String saved(String key) {
        return appContext.settingsDao.get(key).orElse(null);
    }

    @Test
    void theWindowOpensWithTheSizeItWasClosedWith() {
        open(database -> {
            saveCharacter(database);
            SettingsDao settings = new SettingsDao(database);
            settings.set(SettingsDao.WINDOW_WIDTH, "1012");
            settings.set(SettingsDao.WINDOW_HEIGHT, "662");
        });
        assertEquals("1012 x 662", inTheWindow(() -> frame.getWidth() + " x " + frame.getHeight()));
        assertEquals(AppInfo.NAME + " " + AppInfo.version(), frame.getTitle());

        runInTheWindow(() -> frame.setSize(1022, 672));
        choose("File", "Exit");

        assertEquals(List.of("1022", "672", "false"), List.of(saved(SettingsDao.WINDOW_WIDTH),
                saved(SettingsDao.WINDOW_HEIGHT), saved(SettingsDao.WINDOW_MAXIMIZED)));
        verify(appContext.voiceService).close();
        verify(tray).remove();
        assertEquals(WindowConstants.EXIT_ON_CLOSE, closing);
    }

    @Test
    void aMaximizedWindowIsMaximizedAgainAndKeepsItsSmallerSize() {
        open(database -> {
            saveCharacter(database);
            SettingsDao settings = new SettingsDao(database);
            settings.set(SettingsDao.WINDOW_WIDTH, "1234");
            settings.set(SettingsDao.WINDOW_HEIGHT, "a lot");
            settings.set(SettingsDao.WINDOW_MAXIMIZED, "true");
        });
        assertEquals(JFrame.MAXIMIZED_BOTH, inTheWindow(frame::getExtendedState));

        runInTheWindow(() -> frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING)));

        assertEquals("true", saved(SettingsDao.WINDOW_MAXIMIZED));
        assertEquals("1234", saved(SettingsDao.WINDOW_WIDTH));
    }

    @Test
    void theFirstThingToDoIsToAddACharacter() {
        open(database -> {
        });

        runInTheWindow(() -> assertEquals(List.of("CharactersDialog"), opened));
    }

    @ParameterizedTest
    @CsvSource({"File, Characters..., CharactersDialog", "Update, Update..., UpdateDialog",
            "Options, Settings..., SettingsDialog", "Options, Alerts..., AlertsDialog",
            "Options, Show Tabs..., TabVisibilityDialog"})
    void eachChoiceInTheMenusOpensItsWindow(String menu, String item, String window) {
        open();
        runInTheWindow(() -> assertEquals(List.of(), opened));

        choose(menu, item);

        assertEquals(List.of(window), opened);
    }

    @Test
    void theDataIsBackedUpAndRestoredFromTheOptions() {
        open();

        choose("Options", "Backup Data...");
        verify(backups).backup();
        verify(backups, never()).restore();

        choose("Options", "Restore Data...");
        verify(backups).restore();
    }

    @Test
    void theAboutWindowSaysWhereTheDataIsAndOpensThePageOfTheApp() {
        open();
        List<String> pages = new ArrayList<>();
        runInTheWindow(() -> {
            MockedStatic<Browser> browser = mockStatic(Browser.class);
            browser.when(() -> Browser.open(anyString())).thenAnswer(call -> pages.add(call.getArgument(0)));
            mocks.add(browser);
        });

        try (Answers answers = new Answers().then(1, 0)) {
            choose("Help", "About " + AppInfo.NAME);
            assertEquals(List.of(), pages);
            choose("Help", "About " + AppInfo.NAME);

            assertEquals(List.of(AppInfo.HOME_PAGE), pages);
            assertTrue(answers.said().getFirst().contains("Your data: " + AppPaths.appDataDir()));
        }
    }

    @Test
    void whatHappensInEveIsShownAsANotification() {
        open();
        verify(tray, timeout(5_000)).showNotification("Belt hunting milestone",
                "Your characters have killed 2,000 NPCs in asteroid belts.");
        ArgumentCaptor<Consumer<Notification>> eve = ArgumentCaptor.captor();
        verify(appContext.notificationService).addListener(eve.capture());
        ArgumentCaptor<Consumer<Notification>> alerts = ArgumentCaptor.captor();
        verify(appContext.alertService).addListener(alerts.capture());
        verify(appContext.alertService).apply();

        eve.getValue().accept(new Notification("Industry job ready", "Rifter x10"));
        alerts.getValue().accept(new Notification("Under attack", "Hauler is shot at"));

        verify(tray, timeout(5_000)).showNotification("Industry job ready", "Rifter x10");
        verify(tray, timeout(5_000)).showNotification("Under attack", "Hauler is shot at");
    }

    @Test
    void whatWasReadInTheBackgroundIsShownAndCountedAsUpdated() {
        open();
        ArgumentCaptor<Runnable> read = ArgumentCaptor.captor();
        verify(appContext.schedulerService).addSnapshotListener(read.capture());

        read.getValue().run();

        verify(updater, timeout(5_000)).reloadCooldowns();
    }

    @Test
    void youAreToldWhatCouldNotBeUpdatedAndCanAddTheCharactersAgain() {
        open();
        ArgumentCaptor<Consumer<DataUpdater.Result>> finished = ArgumentCaptor.captor();
        verify(updater).addFinishedListener(finished.capture());

        try (Answers answers = new Answers().then(1, 0)) {
            finish(finished, List.of(), List.of());
            assertEquals(List.of(), answers.said());

            finish(finished, List.of("Assets of Hauler (HTTP 500)"), List.of());
            assertTrue(answers.said().getFirst().contains("These updates failed"));
            assertEquals(2, answers.left());

            finish(finished, List.of("Assets of Hauler (HTTP 500)"), List.of("Alt <1>"));
            assertTrue(answers.said().getLast().contains("Add Alt &lt;1&gt; again."));
            assertTrue(answers.said().getLast().contains("These updates failed"));
            assertEquals(List.of(), opened);

            finish(finished, List.of(), List.of("Alt", "Scout"));
            assertTrue(answers.said().getLast().contains("Add Alt, Scout again."));
            assertEquals(List.of("CharactersDialog"), opened);
        }
    }

    private void finish(ArgumentCaptor<Consumer<DataUpdater.Result>> finished, List<String> failures,
                        List<String> needLogin) {
        runInTheWindow(() -> finished.getValue().accept(new DataUpdater.Result(failures, needLogin)));
    }
}
