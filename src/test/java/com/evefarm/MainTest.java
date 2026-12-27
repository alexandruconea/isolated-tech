package com.evefarm;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.service.SchedulerService;
import com.evefarm.ui.base.BackgroundSaver;
import com.formdev.flatlaf.FlatLaf;
import com.sun.jna.Native;
import com.sun.jna.platform.win32.Shell32Util;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.JDBC;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
