package com.evefarm.ui;

import com.evefarm.service.BackupRestoreService;
import com.evefarm.service.BackupRestoreService.PasswordNeeds;
import com.evefarm.service.BackupRestoreService.Staged;
import com.evefarm.ui.base.Answers;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.WrongPasswordException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JOptionPane;
import javax.swing.JPasswordField;
import java.awt.Container;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BackupRestoreFlowTest {

    private static final String STAGED = "Restore staged. The app will now close - reopen it to finish the restore.";
    private static final int RESTORE_LOGINS = 0;
    private static final int WITHOUT_LOGINS = 1;
    private static final int CANCEL = 2;

    private final Path backup = Path.of("copies", "evefarm.db");
    private final BackupRestoreService service = mock(BackupRestoreService.class);
    private final List<Boolean> menus = new CopyOnWriteArrayList<>();
    private volatile int closed;

    @Test
    void theRestoreSaysWhereTheGamelogsWentAndWhoToAddAgain() {
        Path logs = Path.of("Gamelogs");

        assertEquals(STAGED, BackupRestoreFlow.stagedMessage(new Staged(List.of(), 0, logs)));
        assertEquals(STAGED + "\n\n1 Gamelog was put back in Gamelogs.",
                BackupRestoreFlow.stagedMessage(new Staged(List.of(), 1, logs)));
        assertEquals(STAGED + "\n\n1,493 Gamelogs were put back in Gamelogs.\n\nAfter it opens, add these "
                        + "characters again (File > Characters... > Add Character...): Barset. Their history is kept.",
                BackupRestoreFlow.stagedMessage(new Staged(List.of("Barset"), 1_493, logs)));
    }

    private void inTheFlow(Consumer<BackupRestoreFlow> action) {
        inTheWindow(() -> {
            action.accept(new BackupRestoreFlow(null, service, menus::add, () -> closed++));
            return null;
        });
    }

    private void untilTheMenusWork() throws Exception {
        Parts.until(() -> menus.equals(List.of(false, true)), menus::toString);
    }

    private void restore(PasswordNeeds needs) {
        when(service.passwordNeeds(backup)).thenReturn(needs);
        inTheFlow(BackupRestoreFlow::restore);
    }

    private static Object type(Container question, String password) {
        Parts.all(question, JPasswordField.class).getFirst().setText(password);
        return RESTORE_LOGINS;
    }

    @Test
    void aBackupIsSavedWhereItWasChosen() throws Exception {
        try (Answers answers = new Answers().then(Path.of("copies", "mine"))) {
            inTheFlow(BackupRestoreFlow::backup);
            untilTheMenusWork();

            Path expected = Path.of("copies", "mine.db");
            verify(service).backupTo(expected);
            assertEquals(List.of("Backup saved to:\n" + expected), answers.said());
        }
    }

    @Test
    void aBackupThatFailsIsTold() throws Exception {
        doThrow(new IOException("The disk is full")).when(service).backupTo(backup);
        try (Answers answers = new Answers().then(backup)) {
            inTheFlow(BackupRestoreFlow::backup);
            untilTheMenusWork();

            assertEquals(List.of("Backup failed: The disk is full"), answers.said());
        }
    }

    @Test
    void nothingIsRestoredUntilTheUserSaysYesAndChoosesAFile() throws Exception {
        try (Answers answers = new Answers().then("no file", JOptionPane.NO_OPTION, JOptionPane.YES_OPTION,
                "no file")) {
            inTheFlow(BackupRestoreFlow::backup);
            inTheFlow(BackupRestoreFlow::restore);
            inTheFlow(BackupRestoreFlow::restore);

            assertEquals(0, answers.left());
            assertTrue(answers.said().getFirst().contains("Restoring will replace ALL current data"));
        }
        verifyNoInteractions(service);
        assertEquals(List.of(), menus);
    }

    @Test
    void aFileThatIsNotABackupIsRefused() throws Exception {
        when(service.validateBackupFile(backup)).thenReturn("It isn't an Isolated Tech database.");
        try (Answers answers = new Answers().then(JOptionPane.YES_OPTION, backup)) {
            inTheFlow(BackupRestoreFlow::restore);
            untilTheMenusWork();

            assertEquals("Can't restore this file:\nIt isn't an Isolated Tech database.", answers.said().getLast());
        }
        verify(service, never()).stageRestore(any(), any());
        assertEquals(0, closed);
    }

    @Test
    void aBackupWithoutProtectedLoginsIsPutInPlaceAndTheAppCloses() throws Exception {
        when(service.stageRestore(backup, null)).thenReturn(new Staged(List.of(), 0, null));
        try (Answers answers = new Answers().then(JOptionPane.YES_OPTION, backup)) {
            restore(new PasswordNeeds(List.of(), false));
            untilTheMenusWork();
            Parts.until(() -> closed == 1, () -> closed);

            assertEquals(STAGED, answers.said().getLast());
        }
    }

    @Test
    void theBackupPasswordIsAskedForAgainUntilItIsRight() throws Exception {
        when(service.stageRestore(backup, "wrong")).thenThrow(new WrongPasswordException());
        when(service.stageRestore(backup, "right")).thenReturn(new Staged(List.of(), 0, null));
        try (Answers answers = new Answers().then(JOptionPane.YES_OPTION, backup)
                .then(question -> type(question, ""))
                .then(question -> type(question, "wrong"))
                .then(question -> type(question, "right"))) {
            restore(new PasswordNeeds(List.of("Malpais Legate", "Sabina"), true));
            Parts.until(() -> closed == 1, () -> closed);

            String ask = "This backup keeps the logins of Malpais Legate, Sabina and the Janice API key protected with "
                    + "a backup password.";
            List<String> asked = answers.said().subList(1, 4);
            assertTrue(asked.get(0).contains(">" + ask), asked.get(0));
            assertTrue(asked.get(1).contains(">" + ask), "an empty password isn't a wrong one: " + asked.get(1));
            assertTrue(asked.get(2).contains(">That password doesn't open this backup's logins. " + ask),
                    asked.get(2));
        }
        assertEquals(List.of(false, true), menus);
    }

    @Test
    void theLoginsCanBeLeftOutOrTheRestoreCancelled() throws Exception {
        when(service.stageRestore(backup, null)).thenReturn(new Staged(List.of("Sabina"), 0, null));
        PasswordNeeds needs = new PasswordNeeds(List.of("Sabina"), false);
        try (Answers answers = new Answers().then(JOptionPane.YES_OPTION, backup, CANCEL,
                JOptionPane.YES_OPTION, backup, WITHOUT_LOGINS)) {
            restore(needs);
            untilTheMenusWork();
            verify(service, never()).stageRestore(any(), any());
            assertEquals(0, closed);

            restore(needs);
            Parts.until(() -> closed == 1, () -> closed);

            assertTrue(answers.said().getLast().contains("add these characters again"), answers.said().getLast());
        }
    }

    @Test
    void aRestoreThatFailsIsToldAndTheAppStaysOpen() throws Exception {
        when(service.stageRestore(backup, null)).thenThrow(new IOException("The disk is full"));
        try (Answers answers = new Answers().then(JOptionPane.YES_OPTION, backup)) {
            restore(new PasswordNeeds(List.of(), false));
            untilTheMenusWork();

            assertEquals("Failed to stage the restore: The disk is full", answers.said().getLast());
        }
        assertEquals(0, closed);
    }

    @Test
    void aFileThatIsAlreadyThereIsNotReplacedWithoutAsking(@TempDir Path folder) throws Exception {
        Path before = Files.writeString(folder.resolve("evefarm.db"), "the backup of yesterday");
        try (Answers answers = new Answers().then(before, JOptionPane.NO_OPTION)) {
            inTheFlow(BackupRestoreFlow::backup);

            assertEquals(List.of("evefarm.db already exists. Replace it?"), answers.said());
        }
        verifyNoInteractions(service);
        assertEquals(List.of(), menus);
    }
}
