package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.Answers;
import com.evefarm.ui.base.Parts;
import com.evefarm.update.ReleaseInfo;
import com.evefarm.update.UpdateInstaller;
import com.evefarm.update.UpdateService;
import com.evefarm.util.AppInfo;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.ScopedMock;

import javax.swing.JFrame;
import javax.swing.Timer;
import java.awt.GraphicsEnvironment;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UpdateChecksTest {

    private static final ReleaseInfo NEW = new ReleaseInfo("1.5.0", "", AppInfo.HOME_PAGE, "app.zip", "", 1, "");
    private static final int AT_START = 0;
    private static final int DAILY = 1;

    private final JFrame frame = mock(JFrame.class);
    private final UpdateService updates = mock(UpdateService.class);
    private final List<ScopedMock> mocks = new ArrayList<>();
    private final List<ActionListener> timers = new ArrayList<>();
    private final List<String> opened = new CopyOnWriteArrayList<>();
    private final List<String> notified = new CopyOnWriteArrayList<>();
    private SettingsDao settings;
    private UpdateChecks checks;
    private String failure;

    @Test
    void theFirstStartUnderTheNewNameSaysHowTheAppWasCalled() {
        String renamed = "\n\nEVE Farm is now called Isolated Tech. Your characters and all your data are here, as you "
                + "left them.";
        assertEquals("Isolated Tech was updated from 1.0.51 to 1.1.0." + renamed,
                UpdateChecks.updated("1.0.51", "1.1.0"));
        assertEquals("Isolated Tech was updated from 1.0.7 to 1.1.0." + renamed,
                UpdateChecks.updated("1.0.7", "1.1.0"));
        assertEquals("Isolated Tech was updated from 1.1.0 to 1.1.1.", UpdateChecks.updated("1.1.0", "1.1.1"));
    }

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        when(updates.isAutoCheckEnabled()).thenReturn(true);
        when(frame.isVisible()).thenReturn(true);
    }

    private void open() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        runInTheWindow(() -> {
            MockedStatic<AppInfo> app = mockStatic(AppInfo.class, CALLS_REAL_METHODS);
            mocks.add(app);
            app.when(AppInfo::version).thenReturn("1.4.0");
            app.when(AppInfo::isDevBuild).thenReturn(false);
            MockedStatic<UpdateInstaller> installs = mockStatic(UpdateInstaller.class);
            mocks.add(installs);
            installs.when(UpdateInstaller::takeUpdateFailure).thenReturn(Optional.ofNullable(failure));
            mocks.add(mockConstruction(Timer.class,
                    (timer, how) -> timers.add((ActionListener) how.arguments().getLast())));
            mocks.add(mockConstruction(AppUpdateDialog.class, (dialog, how) -> doAnswer(call ->
                    opened.add(((ReleaseInfo) how.arguments().get(3)).version())).when(dialog).setVisible(true)));
            checks = new UpdateChecks(frame, settings, updates, mock(UpdateInstaller.class),
                    (caption, text) -> notified.add(caption + " - " + text), () -> {
            });
            checks.start();
        });
    }

    @AfterEach
    void putBack() {
        runInTheWindow(this::closeMocks);
    }

    private void closeMocks() {
        mocks.forEach(ScopedMock::close);
        mocks.clear();
    }

    private void found(ReleaseInfo release) {
        when(updates.findNewerRelease(any())).thenReturn(Optional.ofNullable(release));
    }

    private void checkBy(int timer) {
        runInTheWindow(() -> timers.get(timer).actionPerformed(null));
    }

    private static void until(List<String> list, String... expected) throws Exception {
        Parts.until(() -> list.equals(List.of(expected)), () -> list);
    }

    private static void untilSaid(Answers answers, String expected) throws Exception {
        Parts.until(() -> answers.said().contains(expected), answers::said);
    }

    @Test
    void askingForANewVersionAlwaysGetsAnAnswer() throws Exception {
        try (Answers answers = new Answers(); LogLines log = new LogLines(UpdateChecks.class.getName())) {
            open();
            found(null);
            runInTheWindow(checks::checkNow);
            untilSaid(answers, "You have the latest version (1.4.0).");

            when(updates.findNewerRelease(any())).thenThrow(new IllegalStateException("no internet"));
            runInTheWindow(checks::checkNow);
            untilSaid(answers, "Couldn't check for updates:\nno internet");
            assertEquals(List.of("INFO: Update check failed"), log.all());
        }
    }

    @Test
    void aVersionYouAskedForOpensItsWindowAndStaysInTheBarUntilYouSkipIt() throws Exception {
        open();
        found(NEW);

        runInTheWindow(checks::checkNow);
        until(opened, "1.5.0");
        assertTrue(checks.notice().isVisible());
        assertEquals("Update available: 1.5.0", checks.notice().getText());

        when(updates.isSkipped(NEW)).thenReturn(true);
        runInTheWindow(() -> checks.notice().doClick());
        assertEquals(List.of("1.5.0", "1.5.0"), opened);
        assertFalse(checks.notice().isVisible());
    }

    @Test
    void aVersionFoundLaterIsOnlyAnnounced() throws Exception {
        open();
        found(NEW);

        checkBy(AT_START);
        until(opened, "1.5.0");

        runInTheWindow(() -> checks.notice().setVisible(false));
        checkBy(DAILY);
        Parts.until(checks.notice()::isVisible, () -> opened);
        assertEquals(List.of("1.5.0"), opened);
        assertEquals(List.of(), notified);

        when(frame.isVisible()).thenReturn(false);
        checkBy(DAILY);
        until(notified, "Isolated Tech 1.5.0 is available - Open Isolated Tech to update.");
        assertEquals(List.of("1.5.0"), opened);
    }

    @Test
    void theChecksDoneByThemselvesLeaveASkippedVersionAlone() throws Exception {
        open();
        found(NEW);
        when(updates.isSkipped(NEW)).thenReturn(true);

        checkBy(AT_START);
        verify(updates, timeout(10_000)).isSkipped(NEW);
        runInTheWindow(() -> assertFalse(checks.notice().isVisible()));
        assertEquals(List.of(), opened);

        when(updates.isAutoCheckEnabled()).thenReturn(false);
        checkBy(DAILY);
        runInTheWindow(checks::checkNow);
        until(opened, "1.5.0");
        verify(updates, times(2)).findNewerRelease(any());
    }

    @Test
    void theFirstStartOfANewVersionSaysSoOnce() {
        settings.set(SettingsDao.LAST_RUN_VERSION, "1.3.0");
        try (Answers answers = new Answers()) {
            open();
            runInTheWindow(() -> assertEquals(List.of("Isolated Tech was updated from 1.3.0 to 1.4.0."),
                    answers.said()));

            putBack();
            open();
            runInTheWindow(() -> assertEquals(1, answers.said().size()));
        }
        assertEquals("1.4.0", settings.get(SettingsDao.LAST_RUN_VERSION).orElseThrow());
    }

    @Test
    void anUpdateThatCouldNotBeInstalledIsExplained() {
        failure = "the disk is full";
        try (Answers answers = new Answers()) {
            open();

            runInTheWindow(() -> assertTrue(answers.said().getFirst().startsWith("The last update couldn't be "
                    + "installed, so Isolated Tech is still on version 1.4.0.\n\nReason: the disk is full")));
        }
    }
}
