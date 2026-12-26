package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.SwingUtilities;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsDaoTest {

    private static final Duration SOON = Duration.ofSeconds(5);
    private static final String DISK_FULL = "CREATE TEMP TRIGGER disk_full BEFORE INSERT ON main.app_settings "
            + "BEGIN SELECT RAISE(ABORT, 'disk full'); END";

    @TempDir
    Path directory;

    private Database database;
    private SettingsDao settings;

    @BeforeEach
    void open() {
        database = new Database(directory.resolve("evefarm.db").toString());
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
    }

    @AfterEach
    void close() {
        database.close();
    }

    private void execute(String sql) throws SQLException {
        synchronized (database) {
            try (Statement statement = database.connection().createStatement()) {
                statement.execute(sql);
            }
        }
    }

    private String value(String sql) throws SQLException {
        synchronized (database) {
            try (Statement statement = database.connection().createStatement();
                 ResultSet rs = statement.executeQuery(sql)) {
                return rs.next() ? rs.getString(1) : "";
            }
        }
    }

    private String inTheDatabase(String key) throws SQLException {
        return value("SELECT value FROM app_settings WHERE key = '" + key + "'");
    }

    private void setInTheWindow(String key, String value) throws Exception {
        SwingUtilities.invokeAndWait(() -> settings.set(key, value));
    }

    private String afterReopening(String key) {
        database.close();
        database = new Database(directory.resolve("evefarm.db").toString());
        return new SettingsDao(database).getOrDefault(key, "");
    }

    @Test
    void aSettingIsReadWhileTheDatabaseIsBusy() {
        settings.set("volume", "80");

        synchronized (database) {
            assertEquals("80", assertTimeoutPreemptively(SOON, () -> settings.getOrDefault("volume", "")));
        }
    }

    @Test
    void theWindowDoesNotWaitForABusyDatabaseToSaveASetting() throws Exception {
        synchronized (database) {
            assertTimeoutPreemptively(SOON, () -> {
                setInTheWindow("volume", "80");
                setInTheWindow("volume", "60");
                assertEquals("60", settings.getOrDefault("volume", ""));
            });
        }

        assertEquals("60", afterReopening("volume"));
    }

    @Test
    void whatAServiceSavesIsInTheDatabaseRightAway() throws SQLException {
        settings.set("volume", "80");

        assertEquals("80", inTheDatabase("volume"));
    }

    @Test
    void aSettingChangedWhileOtherDataIsSavedDoesNotEndThatSaveEarly() throws SQLException {
        assertThrows(IllegalStateException.class, () -> database.transaction("Failed", connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("INSERT INTO table_column_width(table_key, widths_json) VALUES ('items', '{}')");
            }
            settings.set("volume", "80");
            throw new IllegalStateException("the rest couldn't be saved");
        }));

        assertEquals("0", value("SELECT COUNT(*) FROM table_column_width"), "half of the data isn't saved");
        assertEquals("80", afterReopening("volume"));
    }

    @Test
    void aSettingThatDidNotChangeIsNotWrittenAgain() throws SQLException {
        settings.set("volume", "80");
        String before = value("SELECT total_changes()");

        settings.set("volume", "80");

        assertEquals(before, value("SELECT total_changes()"));
    }

    @Test
    void whatCouldNotBeSavedIsSavedWithTheNextChange() throws SQLException {
        execute(DISK_FULL);
        assertThrows(IllegalStateException.class, () -> settings.set("volume", "80"));
        execute("DROP TRIGGER disk_full");

        settings.set("rate", "72.5");

        assertEquals("80", inTheDatabase("volume"));
        assertEquals("72.5", inTheDatabase("rate"));
    }

    private void setInTheWindowWhileTheDiskIsFull(String key, String value) throws Exception {
        CountDownLatch notSaved = new CountDownLatch(1);
        Handler reported = new Handler() {
            @Override
            public void publish(LogRecord message) {
                notSaved.countDown();
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        Logger log = Logger.getLogger("com.evefarm.db.SavedTexts");
        log.setUseParentHandlers(false);
        log.addHandler(reported);
        try {
            execute(DISK_FULL);
            setInTheWindow(key, value);
            assertTrue(notSaved.await(5, TimeUnit.SECONDS), "the failed save is in the log");
            execute("DROP TRIGGER disk_full");
        } finally {
            log.removeHandler(reported);
            log.setUseParentHandlers(true);
        }
    }

    @Test
    void whatTheWindowCouldNotSaveIsSavedWhenTheAppCloses() throws Exception {
        setInTheWindowWhileTheDiskIsFull("volume", "80");

        assertEquals("80", afterReopening("volume"));
    }

    @Test
    void whatTheWindowCouldNotSaveIsInTheNextBackup() throws Exception {
        setInTheWindowWhileTheDiskIsFull("volume", "80");
        Path backup = directory.resolve("evefarm-backup.db");

        database.copyTo(backup);

        Database copy = new Database(backup.toString());
        try {
            assertEquals("80", new SettingsDao(copy).getOrDefault("volume", ""));
        } finally {
            copy.close();
        }
    }

    @Test
    void everyStoreOfTheSameDatabaseSeesTheSameSettings() {
        SettingsDao other = new SettingsDao(database);
        settings.set("volume", "80");

        assertEquals("80", other.getOrDefault("volume", ""));
    }

    @Test
    void aSettingWithoutAValueCountsAsMissing() throws SQLException {
        settings.set("volume", "80");
        settings.set("volume", null);

        assertEquals("100", settings.getOrDefault("volume", "100"));
        assertEquals("", inTheDatabase("volume"));
    }

    @Test
    void numbersFallBackToTheDefaultWhenMissingOrBroken() {
        settings.set("volume", " 80 ");
        settings.set("rate", "72.5");
        settings.set("broken", "abc");
        settings.set("nan", "NaN");

        assertEquals(80, settings.getInt("volume", 100));
        assertEquals(100, settings.getInt("missing", 100));
        assertEquals(100, settings.getInt("broken", 100));
        assertEquals(72.5, settings.getDouble("rate", 0));
        assertEquals(500, settings.getDouble("broken", 500));
        assertEquals(500, settings.getDouble("nan", 500));
        assertEquals(500, settings.getDouble("missing", 500));
    }
}
