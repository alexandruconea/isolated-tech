package com.evefarm.ui;

import com.evefarm.ui.base.Answers;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.scale.ScaledLook;
import com.evefarm.update.ReleaseInfo;
import com.evefarm.update.UpdateInstaller;
import com.evefarm.update.UpdateInstaller.PreparedUpdate;
import com.evefarm.update.UpdateInstaller.Progress;
import com.evefarm.update.UpdateService;
import com.evefarm.util.AppInfo;
import com.evefarm.util.Browser;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.mockito.stubbing.Answer;

import javax.swing.JEditorPane;
import javax.swing.JProgressBar;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppUpdateDialogTest {

    private static final long MEGABYTE = 1024 * 1024;
    private static final String PAGE = AppInfo.HOME_PAGE + "/releases/tag/v9.9.9";

    @TempDir
    private Path installed;

    private final UpdateInstaller installer = mock(UpdateInstaller.class);
    private final UpdateService updates = mock(UpdateService.class);
    private final CountDownLatch halfway = new CountDownLatch(1);
    private final CountDownLatch goOn = new CountDownLatch(1);
    private volatile int closed;
    private AppUpdateDialog dialog;

    private static ReleaseInfo release() {
        return new ReleaseInfo("9.9.9", "## What is new\n- A market", PAGE, "IsolatedTech.zip",
                AppInfo.HOME_PAGE + "/releases/download/v9.9.9/IsolatedTech.zip", 20 * MEGABYTE,
                AppInfo.HOME_PAGE + "/releases/download/v9.9.9/IsolatedTech.zip.sig");
    }

    private void open(ReleaseInfo release, Optional<Path> folder) {
        assumeFalse(GraphicsEnvironment.isHeadless());
        dialog = inTheWindow(() -> {
            try (MockedStatic<UpdateInstaller> where = mockStatic(UpdateInstaller.class)) {
                where.when(UpdateInstaller::installDirectory).thenReturn(folder);
                return new AppUpdateDialog(null, installer, updates, release, () -> closed++);
            }
        });
    }

    private void openInstalled(Answer<PreparedUpdate> prepare) throws Exception {
        when(installer.canInstall(installed)).thenReturn(true);
        when(installer.prepare(any(), any(), any())).thenAnswer(prepare);
        open(release(), Optional.of(installed));
    }

    @AfterEach
    void tearDown() {
        if (dialog != null) {
            runInTheWindow(dialog::dispose);
        }
    }

    private PreparedUpdate prepared() {
        return new PreparedUpdate(installed, installed.resolveSibling("new"));
    }

    private PreparedUpdate afterAWait(Progress progress) throws InterruptedException {
        progress.report("Downloading", 5 * MEGABYTE, 20 * MEGABYTE);
        halfway.countDown();
        assertTrue(goOn.await(20, TimeUnit.SECONDS));
        return prepared();
    }

    private boolean says(String text) {
        return Parts.texts(dialog).contains(text);
    }

    private String shown() {
        return Parts.texts(dialog).toString();
    }

    private void pressOnThePage(String button, String expectedPage) {
        runInTheWindow(() -> {
            try (MockedStatic<Browser> browser = mockStatic(Browser.class)) {
                Parts.button(dialog, button).doClick();
                browser.verify(() -> Browser.open(expectedPage));
            }
        });
    }

    @Test
    void whenItCannotReplaceItselfTheNewVersionIsDownloadedFromItsPage() {
        open(release(), Optional.empty());

        pressOnThePage("Release Page", PAGE);
        assertTrue(dialog.isDisplayable());
        pressOnThePage("Download", PAGE);

        assertFalse(dialog.isDisplayable());
    }

    @Test
    @ExtendWith(ScaledLook.class)
    void whatIsNewIsWrittenInLargerLettersInALargerApp() {
        open(release(), Optional.empty());
        JEditorPane notes = Parts.all(dialog, JEditorPane.class).getFirst();
        int before = inTheWindow(() -> notes.getPreferredSize().height - notes.getInsets().top * 2);

        ScaledLook.scale(200);
        assertEquals(2.0 * before, inTheWindow(() -> notes.getPreferredSize().height - notes.getInsets().top * 2), 8);
    }

    @Test
    void theNewVersionIsPreparedAndThenTheAppClosesToBeReplaced() throws Exception {
        openInstalled(call -> afterAWait(call.getArgument(2)));
        when(installer.launchSwap(prepared())).thenReturn(true);

        Parts.press(dialog, "Update Now");
        assertTrue(halfway.await(20, TimeUnit.SECONDS));
        Parts.until(() -> says("Downloading - 5 of 20 MB"), this::shown);

        assertEquals(250, Parts.all(dialog, JProgressBar.class).getFirst().getValue());
        assertFalse(Parts.button(dialog, "Update Now").isEnabled());
        assertFalse(Parts.button(dialog, "Skip This Version").isEnabled());
        assertEquals(0, closed);
        goOn.countDown();
        Parts.until(() -> closed == 1, this::shown);
        assertTrue(says("Restarting into 9.9.9..."), this::shown);
        assertFalse(Parts.button(dialog, "Cancel").isEnabled(), "it is too late to cancel");
    }

    @Test
    void whenWindowsDoesNotAllowItNothingIsChanged() throws Exception {
        when(installer.needsAdministrator(installed)).thenReturn(true);
        openInstalled(call -> prepared());
        when(installer.launchSwap(any())).thenReturn(false);
        assertTrue(shown().contains("Windows will ask you to allow the update"), this::shown);

        try (Answers answers = new Answers()) {
            Parts.press(dialog, "Update Now");
            Parts.until(() -> !answers.said().isEmpty(), this::shown);

            assertTrue(answers.said().getFirst().startsWith("Windows didn't allow the update, so nothing was"));
        }
        assertTrue(Parts.button(dialog, "Update Now").isEnabled(), "it can be tried again");
        assertEquals(0, closed);
    }

    @Test
    void anUpdateThatFailsIsToldAndCanBeTriedAgain() throws Exception {
        openInstalled(call -> {
            throw new IOException("The signature isn't ours");
        });

        try (Answers answers = new Answers(); LogLines log = new LogLines(AppUpdateDialog.class.getName())) {
            Parts.press(dialog, "Update Now");
            Parts.until(() -> !answers.said().isEmpty(), this::shown);

            assertEquals(List.of("The update couldn't be installed:\nThe signature isn't ours\n\nNothing was changed. "
                    + "You can try again or download it from the release page."), answers.said());
            assertEquals(1, log.all().size());
        }
        assertTrue(Parts.button(dialog, "Update Now").isEnabled());
        assertTrue(Parts.button(dialog, "Later").isEnabled());
        verify(installer, never()).launchSwap(any());
    }

    @Test
    void theDownloadStopsWhenItIsCancelled() throws Exception {
        AtomicBoolean wentOn = new AtomicBoolean();
        openInstalled(call -> {
            afterAWait(call.getArgument(2));
            call.getArgument(2, Progress.class).report("Downloading", 6 * MEGABYTE, 20 * MEGABYTE);
            wentOn.set(true);
            return prepared();
        });

        cancelHalfway();

        assertFalse(wentOn.get());
        verify(installer, never()).launchSwap(any());
    }

    @Test
    void whatWasAlreadyPreparedIsRemovedWhenItIsCancelled() throws Exception {
        openInstalled(call -> afterAWait(call.getArgument(2)));

        cancelHalfway();

        verify(installer).discard(prepared());
        verify(installer, never()).launchSwap(any());
    }

    private void cancelHalfway() throws Exception {
        Parts.press(dialog, "Update Now");
        assertTrue(halfway.await(20, TimeUnit.SECONDS));
        Parts.press(dialog, "Cancel");
        assertTrue(says("Cancelling..."), this::shown);
        goOn.countDown();
        Parts.until(() -> says("Cancelled - nothing was changed."), this::shown);
        assertTrue(Parts.button(dialog, "Update Now").isEnabled());
        assertEquals(0, closed);
    }

    @Test
    void aVersionCanBeSkippedOrLeftForLater() {
        ReleaseInfo release = release();
        open(release, Optional.empty());
        runInTheWindow(() -> dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING)));
        assertFalse(dialog.isDisplayable());
        verify(updates, never()).skip(any());

        open(release, Optional.empty());
        Parts.press(dialog, "Skip This Version");

        verify(updates).skip(release);
        assertFalse(dialog.isDisplayable());
    }

    @Test
    void aFolderItCannotChangeIsNamed() {
        when(installer.canInstall(installed)).thenReturn(false);
        open(release(), Optional.of(installed));

        assertTrue(shown().contains("so it can't update itself. Download the new version"), this::shown);
        assertTrue(Parts.button(dialog, "Download").isEnabled());
    }
}
