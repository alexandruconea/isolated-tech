package com.evefarm.ui.base;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileFilter;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FileChoiceTest {

    @TempDir
    private Path folder;

    private Optional<Path> save(String proposed) {
        return inTheWindow(() -> FileChoice.toSave(null, "Save", "Text file", proposed));
    }

    @Test
    void aNameWithoutTheExtensionGetsItAndOneThatHasItIsKept() {
        try (Answers answers = new Answers().then(folder.resolve("spawns"), folder.resolve("Spawns.TXT"),
                folder.resolve("spawns.pdf"), "cancelled")) {
            assertEquals(Optional.of(folder.resolve("spawns.txt")), save("spawns-2026-12-28.txt"));
            assertEquals(Optional.of(folder.resolve("Spawns.TXT")), save("spawns-2026-12-28.txt"));
            assertEquals(Optional.of(folder.resolve("spawns.pdf.txt")), save("spawns-2026-12-28.txt"));
            assertEquals(Optional.empty(), save("spawns-2026-12-28.txt"));
            assertEquals(List.of(), answers.said());
        }
    }

    @Test
    void aFileThatIsAlreadyThereIsReplacedOnlyWhenTheUserSaysSo() throws Exception {
        Path before = Files.writeString(folder.resolve("spawns.txt"), "the report of yesterday");
        try (Answers answers = new Answers().then(folder.resolve("spawns"), JOptionPane.NO_OPTION, before,
                JOptionPane.YES_OPTION)) {
            assertEquals(Optional.empty(), save("spawns.txt"));
            assertEquals(Optional.of(before), save("spawns.txt"));
            assertEquals(List.of("spawns.txt already exists. Replace it?", "spawns.txt already exists. Replace it?"),
                    answers.said());
        }
    }

    private static final class NeverShown extends JFileChooser {

        private NeverShown(Path folder) {
            super(folder.toFile());
        }

        @Override
        public int showOpenDialog(Component parent) {
            return CANCEL_OPTION;
        }

        @Override
        public int showSaveDialog(Component parent) {
            return CANCEL_OPTION;
        }
    }

    private JFileChooser shownBy(Supplier<Optional<Path>> choice) {
        assumeFalse(GraphicsEnvironment.isHeadless());
        return inTheWindow(() -> {
            JFileChooser chooser = new NeverShown(folder);
            try (MockedStatic<FileChoice> files = mockStatic(FileChoice.class, CALLS_REAL_METHODS)) {
                files.when(() -> FileChoice.ask(any(), any())).thenAnswer(call -> {
                    ToIntFunction<JFileChooser> show = call.getArgument(1);
                    show.applyAsInt(chooser);
                    return Optional.empty();
                });
                assertEquals(Optional.empty(), choice.get());
            }
            return chooser;
        });
    }

    @Test
    void theWindowStartsWithTheProposedNameOrInTheFolderInUse() throws Exception {
        File inUse = Files.createDirectories(folder.resolve("in use")).toRealPath().toFile();

        JFileChooser saving = shownBy(() -> FileChoice.toSave(null, "Save", "PDF document", "kills-report-all.pdf"));
        assertEquals("kills-report-all.pdf", saving.getSelectedFile().getName());
        assertEquals("PDF document (*.pdf)", saving.getFileFilter().getDescription());
        assertFalse(saving.getFileFilter().accept(new File("notes.txt")));

        JFileChooser opening = shownBy(() -> FileChoice.toOpen(null, "Open", "Database", "db", inUse.toPath()));
        assertEquals(inUse, opening.getCurrentDirectory());
        assertTrue(opening.getFileFilter().accept(new File("evefarm.db")));

        JFileChooser folders = shownBy(() -> FileChoice.folder(null, "Folder", " " + inUse + " ", true));
        assertEquals(inUse, folders.getCurrentDirectory());
        assertEquals(JFileChooser.DIRECTORIES_ONLY, folders.getFileSelectionMode());
        assertFalse(folders.isFileHidingEnabled());
        assertTrue(shownBy(() -> FileChoice.folder(null, "Folder", "", false)).isFileHidingEnabled());
    }

    @Test
    void severalFilesAndFoldersCanBeChosenAtOnce() {
        try (MockedConstruction<JFileChooser> choosers = mockConstruction(JFileChooser.class, (chooser, made) -> {
            when(chooser.showOpenDialog(any())).thenReturn(
                    made.getCount() == 1 ? JFileChooser.APPROVE_OPTION : JFileChooser.CANCEL_OPTION);
            when(chooser.getSelectedFiles()).thenReturn(new File[]{folder.resolve("a.zip").toFile(), folder.toFile()});
        })) {
            assertEquals(List.of(folder.resolve("a.zip"), folder),
                    FileChoice.several(null, "Import", "Templates", "json", "zip"));
            assertEquals(List.of(), FileChoice.several(null, "Import", "Templates", "json", "zip"));

            JFileChooser shown = choosers.constructed().getFirst();
            verify(shown).setMultiSelectionEnabled(true);
            verify(shown).setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
            ArgumentCaptor<FileFilter> filter = ArgumentCaptor.forClass(FileFilter.class);
            verify(shown).setFileFilter(filter.capture());
            assertEquals("Templates (*.json, *.zip)", filter.getValue().getDescription());
            assertTrue(filter.getValue().accept(new File("pack.ZIP")));
        }
    }
}
