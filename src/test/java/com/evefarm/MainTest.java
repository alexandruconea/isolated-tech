package com.evefarm;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.model.EveCharacter;
import com.evefarm.service.BackupRestoreService;
import com.evefarm.service.SchedulerService;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.util.AppPaths;
import com.evefarm.util.LogLines;
import com.formdev.flatlaf.FlatLaf;
import com.sun.jna.Native;
import com.sun.jna.platform.win32.Shell32Util;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.sqlite.JDBC;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class MainTest {

    @Test
    void aWindowThatCantBeOpenedIsReported(@TempDir Path home) throws Exception {
        assertReported(home, System.getProperty("java.class.path"), "HeadlessException");
    }

    @Test
    void aMissingPartOfTheAppIsReported(@TempDir Path home) throws Exception {
        List<String> withoutJackson = new ArrayList<>();
        for (Class<?> part : List.of(Main.class, JDBC.class, FlatLaf.class, Native.class, Shell32Util.class)) {
            withoutJackson.add(Path.of(part.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
        }
        assertReported(home, String.join(File.pathSeparator, withoutJackson), "A part of the app couldn't be loaded: ");
    }

    @Test
    void whatWasJustSavedInTheWindowIsKeptWhenTheAppCloses(@TempDir Path folder) {
        String file = folder.resolve("evefarm.db").toString();
        Database database = new Database(file);
        MigrationRunner.run(database);
        CharacterDao characters = new CharacterDao(database);
        SchedulerService scheduler = mock(SchedulerService.class);

        BackgroundSaver.save(null, "", "add the character", () -> {
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(200));
            characters.upsert(1, "Malpais Legate", List.of(), "owner");
        }, () -> {
        });
        Main.close(scheduler, database);

        Database reopened = new Database(file);
        assertEquals("Malpais Legate", new CharacterDao(reopened).listAll().getFirst().characterName());
        reopened.close();
    }

    @Test
    void aBackupPutInPlaceIsOpened(@TempDir Path home) throws Exception {
        inHome(home, () -> {
            data(AppPaths.databaseFile(), "Malpais Legate").close();
            data(AppPaths.pendingRestoreFile(), "Sabina Preda").close();

            Main.OpenedData opened = Main.openData(BackupRestoreService.applyPendingRestoreIfAny());

            assertEquals(List.of("Sabina Preda"), charactersIn(opened));
            assertEquals(Optional.empty(), opened.restoreProblem());
            opened.database().close();
            return null;
        });
    }

    @Test
    void aBackupThatCannotBeOpenedGivesTheDataFromBeforeBack(@TempDir Path home) throws Exception {
        inHome(home, () -> {
            data(AppPaths.databaseFile(), "Malpais Legate").close();
            try (LogLines log = new LogLines("com.evefarm")) {
                Database newer = data(AppPaths.pendingRestoreFile(), "Sabina Preda");
                try (Statement statement = newer.connection().createStatement()) {
                    statement.execute("INSERT INTO schema_version(version, applied_at) VALUES (9999, 'later')");
                }
                newer.close();

                Main.OpenedData opened = Main.openData(BackupRestoreService.applyPendingRestoreIfAny());

                assertEquals(List.of("Malpais Legate"), charactersIn(opened));
                assertEquals(Optional.of("The backup you restored couldn't be opened, so Isolated Tech put your "
                        + "previous data back."), opened.restoreProblem());
                assertTrue(log.all().contains("SEVERE: The restored database couldn't be opened"),
                        log.all().toString());
                opened.database().close();
            }
            return null;
        });
    }

    @Test
    void aBackupThatCouldNotBePutInPlaceIsTold(@TempDir Path home) throws Exception {
        inHome(home, () -> {
            data(AppPaths.databaseFile(), "Malpais Legate").close();

            Main.OpenedData opened = Main.openData(new BackupRestoreService.Restore(Optional.empty(), true));

            assertEquals(List.of("Malpais Legate"), charactersIn(opened));
            assertTrue(opened.restoreProblem().orElseThrow().contains("kept the data you had"));
            opened.database().close();
            return null;
        });
    }

    @Test
    void dataThatCannotBeOpenedStopsTheAppWhenNothingWasRestored(@TempDir Path home) throws Exception {
        inHome(home, () -> {
            Files.createDirectories(AppPaths.appDataDir());
            Files.writeString(AppPaths.databaseFile(), "this is not a database, but it is long enough to be read");

            assertThrows(RuntimeException.class,
                    () -> Main.openData(BackupRestoreService.applyPendingRestoreIfAny()));

            Files.delete(AppPaths.databaseFile());
            return null;
        });
    }

    @ParameterizedTest
    @CsvSource({"system, LightLaf", "flatlaf-dark, FlatDarkLaf", "eve, EveLaf", "new-eden, NewEdenLaf",
            "adwaita, AdwaitaLaf", "denk, DenkLaf"})
    void theThemeOfTheSettingsIsInstalled(String theme, String look) throws Exception {
        LookAndFeel before = UIManager.getLookAndFeel();
        try (LogLines log = new LogLines("com.evefarm")) {
            SwingUtilities.invokeAndWait(() -> Main.installLookAndFeel(theme));

            assertEquals(look, UIManager.getLookAndFeel().getClass().getSimpleName());
            assertEquals(List.of(), log.all());
        } finally {
            SwingUtilities.invokeAndWait(() -> putBack(before));
        }
    }

    private static void putBack(LookAndFeel look) {
        FlatLaf.unregisterCustomDefaultsSource("com.evefarm.ui.theme");
        UIManager.put("ToolTipUI", null);
        JFrame.setDefaultLookAndFeelDecorated(false);
        JDialog.setDefaultLookAndFeelDecorated(false);
        try {
            UIManager.setLookAndFeel(look);
        } catch (UnsupportedLookAndFeelException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Database data(Path file, String character) {
        Database database = new Database(file.toString());
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(1, character, List.of(), "owner");
        return database;
    }

    private static List<String> charactersIn(Main.OpenedData opened) {
        return new CharacterDao(opened.database()).listAll().stream().map(EveCharacter::characterName).toList();
    }

    private static void inHome(Path home, Callable<Void> work) throws Exception {
        String before = System.setProperty("user.home", home.toString());
        try {
            work.call();
        } finally {
            System.setProperty("user.home", before);
        }
    }

    private static void assertReported(Path home, String classPath, String reason) throws Exception {
        Path output = home.resolve("output.txt");
        Process app = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Djava.awt.headless=true", "-Duser.home=" + home, "-Dhttps.proxyHost=127.0.0.1", "-Dhttps.proxyPort=9",
                "--enable-native-access=ALL-UNNAMED", "-cp", classPath, Main.class.getName())
                .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertTrue(app.waitFor(60, TimeUnit.SECONDS), "the app closed by itself");
            String said = Files.readString(output);
            assertTrue(said.contains("Isolated Tech couldn't start:\n" + reason), said);
            assertEquals(1, app.exitValue());
        } finally {
            app.destroyForcibly().waitFor();
        }
    }
}
