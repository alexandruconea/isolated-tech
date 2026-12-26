package com.evefarm.db;

import com.evefarm.util.Elsewhere;
import com.evefarm.util.LogLines;
import com.evefarm.util.Threads;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseReadTest {

    private static final int AT_THE_SAME_TIME = 3;
    private static final String COUNT_FOR_EVER =
            "WITH RECURSIVE number(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM number) SELECT COUNT(*) FROM number";

    @TempDir
    Path directory;

    private Database database;

    @BeforeEach
    void open() {
        database = withItems(directory.resolve("evefarm.db").toString());
    }

    @AfterEach
    void close() {
        database.close();
    }

    private static Database withItems(String location) {
        Database opened = new Database(location);
        opened.transaction("Failed", connection -> {
            execute(connection, "CREATE TABLE item(id INTEGER)");
            execute(connection, "INSERT INTO item VALUES (1), (2), (3)");
        });
        return opened;
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static String items(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT group_concat(id, ',') FROM (SELECT id FROM item ORDER BY id)")) {
            rs.next();
            return rs.getString(1);
        }
    }

    private String items() {
        return database.read("the items", DatabaseReadTest::items);
    }

    private static Void add(Database database, int id) {
        database.transaction("Failed to save the items",
                connection -> execute(connection, "INSERT INTO item VALUES (" + id + ")"));
        return null;
    }

    @Test
    void dataIsReadWhileOtherDataIsStillBeingSaved() {
        database.transaction("Failed", connection -> {
            execute(connection, "INSERT INTO item VALUES (4)");
            assertEquals("1,2,3", Elsewhere.inTheBackground(this::items));
            assertEquals("1,2,3", Elsewhere.inTheWindow(this::items));
        });

        assertEquals("1,2,3,4", items());
    }

    @Test
    void theWindowDoesNotWaitForLongReadsInTheBackground() throws InterruptedException {
        CountDownLatch started = new CountDownLatch(AT_THE_SAME_TIME);
        CountDownLatch end = new CountDownLatch(1);
        for (int i = 0; i < AT_THE_SAME_TIME; i++) {
            Threads.start("long-read", () -> database.read("the items", connection -> {
                started.countDown();
                waitFor(end);
                return null;
            }));
        }

        assertTrue(waitFor(started), "the long reads run at the same time");
        assertEquals("1,2,3", Elsewhere.inTheWindow(this::items));

        end.countDown();
        assertEquals("1,2,3", Elsewhere.inTheBackground(this::items));
    }

    private static boolean waitFor(CountDownLatch latch) {
        try {
            return latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void aReadSeesTheSameDataFromStartToEnd() {
        List<String> seen = database.read("the items", connection -> {
            String before = items(connection);
            Elsewhere.inTheBackground(() -> add(database, 4));
            return List.of(before, items(connection), items());
        });

        assertEquals(List.of("1,2,3", "1,2,3", "1,2,3"), seen);
        assertEquals("1,2,3,4", items());
    }

    @Test
    void everyNewReadSeesWhatWasSavedBefore() {
        items();
        add(database, 4);
        assertEquals("1,2,3,4", items());
        add(database, 5);
        assertEquals("1,2,3,4,5", items());
    }

    private void withEveryKindOfDatabase(Consumer<Database> check) {
        check.accept(database);
        Database memory = withItems(":memory:");
        try {
            check.accept(memory);
        } finally {
            memory.close();
        }
    }

    @Test
    void aReadInTheMiddleOfASaveSeesWhatIsNotYetFinished() {
        withEveryKindOfDatabase(each -> assertEquals("1,2,3,4", each.transactionResult("Failed", connection -> {
            execute(connection, "INSERT INTO item VALUES (4)");
            return each.read("the items", DatabaseReadTest::items);
        })));
    }

    @Test
    void savingInTheMiddleOfAReadIsRefused() {
        withEveryKindOfDatabase(each -> {
            IllegalStateException refused = assertThrows(IllegalStateException.class,
                    () -> each.read("the items", connection -> add(each, 4)));

            assertEquals("Failed to save the items in the middle of a read", refused.getMessage());
            assertEquals("1,2,3", each.read("the items", DatabaseReadTest::items));
            add(each, 5);
            assertEquals("1,2,3,5", each.read("the items", DatabaseReadTest::items));
        });
    }

    @Test
    void aReadCanNotChangeTheData() {
        withEveryKindOfDatabase(each -> {
            IllegalStateException refused = assertThrows(IllegalStateException.class,
                    () -> each.read("the items", connection -> {
                        execute(connection, "DELETE FROM item");
                        return null;
                    }));

            assertEquals("Failed to read the items", refused.getMessage());
            assertInstanceOf(SQLException.class, refused.getCause());
            assertEquals("1,2,3", each.read("the items", DatabaseReadTest::items));
            add(each, 4);
        });
    }

    @Test
    void readsThatFailLeaveRoomForTheNextOnes() {
        IllegalArgumentException failure = new IllegalArgumentException("broken row");
        for (int i = 0; i <= AT_THE_SAME_TIME; i++) {
            assertSame(failure, assertThrows(IllegalArgumentException.class,
                    () -> database.read("the items", connection -> {
                        items(connection);
                        throw failure;
                    })));
            assertThrows(IllegalStateException.class, () -> database.read("the items", connection -> {
                execute(connection, "SELECT * FROM missing_table");
                return null;
            }));
        }
        add(database, 4);

        assertEquals("1,2,3,4", Elsewhere.inTheBackground(this::items));
    }

    @ParameterizedTest
    @ValueSource(strings = {"evefarm.db-wal", "evefarm.db-shm"})
    void closingLeavesOnlyTheDatabaseItself(String extra) throws IOException {
        items();
        Elsewhere.inTheWindow(this::items);
        assertTrue(Files.exists(directory.resolve(extra)));

        database.close();

        assertFalse(Files.exists(directory.resolve(extra)));
    }

    @Test
    void closingStopsAReadThatIsStillRunning() {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch stopped = new CountDownLatch(1);
        Threads.start("long-read", () -> {
            assertThrows(IllegalStateException.class, () -> database.read("the numbers", connection -> {
                started.countDown();
                execute(connection, COUNT_FOR_EVER);
                return null;
            }));
            stopped.countDown();
        });
        assertTrue(waitFor(started));

        Elsewhere.inTheBackground(() -> {
            database.close();
            return null;
        });

        assertTrue(waitFor(stopped));
        assertThrows(IllegalStateException.class, this::items);
    }

    @Test
    void aSlowReadIsInTheLogWhenTheWindowWaitedForIt() {
        try (LogLines log = new LogLines("com.evefarm.db.Database")) {
            Elsewhere.inTheBackground(this::readSlowly);
            assertEquals(List.of(), log.all());

            Elsewhere.inTheWindow(this::readSlowly);
            assertTrue(log.all().getFirst().matches("INFO: Reading the items took \\d+ ms, and the window waited for it"),
                    log.all().toString());
        }
    }

    private String readSlowly() {
        return database.read("the items", connection -> {
            try {
                Thread.sleep(Database.SLOW_FOR_THE_WINDOW_MILLIS);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            return items(connection);
        });
    }
}
