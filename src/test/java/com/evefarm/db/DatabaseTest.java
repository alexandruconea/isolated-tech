package com.evefarm.db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseTest {

    private static final int NORMAL = 1;
    private static final int FULL = 2;

    private Database database;

    @BeforeEach
    void open() throws SQLException {
        database = new Database(":memory:");
        try (Statement statement = database.connection().createStatement()) {
            statement.execute("CREATE TABLE item(id INTEGER)");
            statement.execute("INSERT INTO item VALUES (1), (2), (3)");
        }
    }

    @AfterEach
    void close() {
        database.close();
    }

    private String items() throws SQLException {
        try (Statement statement = database.connection().createStatement();
             ResultSet rs = statement.executeQuery("SELECT group_concat(id, ',') FROM (SELECT id FROM item ORDER BY id)")) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static void replaceWithTen(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM item");
            statement.executeUpdate("INSERT INTO item VALUES (10)");
        }
    }

    @Test
    void finishedWorkIsSaved() throws SQLException {
        database.transaction("Failed", DatabaseTest::replaceWithTen);

        assertEquals("10", items());
        assertTrue(database.connection().getAutoCommit());
    }

    @Test
    void anErrorHalfwayKeepsEverythingAsItWas() throws SQLException {
        IllegalArgumentException failure = new IllegalArgumentException("broken row");

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> database.transaction("Failed", connection -> {
                    replaceWithTen(connection);
                    throw failure;
                }));

        assertSame(failure, thrown);
        assertEquals("1,2,3", items());
        assertTrue(database.connection().getAutoCommit());
    }

    @Test
    void aDatabaseErrorIsReportedWithTheMessageAndRolledBack() throws SQLException {
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> database.transaction("Failed to save the items", connection -> {
                    replaceWithTen(connection);
                    try (Statement statement = connection.createStatement()) {
                        statement.execute("INSERT INTO missing_table VALUES (1)");
                    }
                }));

        assertEquals("Failed to save the items", thrown.getMessage());
        assertInstanceOf(SQLException.class, thrown.getCause());
        assertEquals("1,2,3", items());
    }

    @Test
    void theResultOfTheWorkIsReturned() throws SQLException {
        int count = database.transactionResult("Failed", connection -> {
            replaceWithTen(connection);
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM item")) {
                rs.next();
                return rs.getInt(1);
            }
        });

        assertEquals(1, count);
        assertEquals("10", items());
    }

    private static int syncLevel(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("PRAGMA synchronous")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Test
    void savingDoesNotWaitForTheDiskEveryTime(@TempDir Path directory) throws SQLException {
        Database file = new Database(directory.resolve("evefarm.db").toString());
        try {
            assertEquals(NORMAL, syncLevel(file.connection()));
        } finally {
            file.close();
        }
    }

    @Test
    void onlyADurableTransactionWaitsForTheDisk(@TempDir Path directory) throws SQLException {
        Database file = new Database(directory.resolve("evefarm.db").toString());
        try {
            assertEquals(FULL, file.durableTransaction("Failed", DatabaseTest::syncLevel));
            assertEquals(NORMAL, syncLevel(file.connection()));

            assertThrows(IllegalStateException.class, () -> file.durableTransaction("Failed", connection -> {
                throw new SQLException("disk full");
            }));
            assertEquals(NORMAL, syncLevel(file.connection()));
        } finally {
            file.close();
        }
    }

    private void addFive(Connection ignored) {
        database.transaction("Failed to add five", connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO item VALUES (5)");
            }
        });
    }

    @Test
    void aSaveInsideAnotherOneIsSavedTogetherWithIt() throws SQLException {
        database.transaction("Failed", connection -> {
            replaceWithTen(connection);
            addFive(connection);
        });

        assertEquals("5,10", items());
        assertTrue(database.connection().getAutoCommit());
    }

    @Test
    void whenTheOuterSaveFailsTheInnerOneIsUndoneToo() throws SQLException {
        assertThrows(IllegalStateException.class, () -> database.transaction("Failed", connection -> {
            addFive(connection);
            throw new SQLException("disk full");
        }));

        assertEquals("1,2,3", items());
        assertTrue(database.connection().getAutoCommit());
    }

    @Test
    void whenTheInnerSaveFailsOnlyItsPartIsUndone() throws SQLException {
        database.transaction("Failed", connection -> {
            addFive(connection);
            assertEquals("Failed to replace the items", assertThrows(IllegalStateException.class,
                    () -> database.transaction("Failed to replace the items", inner -> {
                        replaceWithTen(inner);
                        throw new SQLException("broken row");
                    })).getMessage());
        });

        assertEquals("1,2,3,5", items());
    }

    @Test
    void theWindowsOwnThreadIsNotAllowedToSave() throws SQLException {
        AssertionError refused = inTheWindow(() -> assertThrows(AssertionError.class,
                () -> database.transaction("Failed to save the item", DatabaseTest::replaceWithTen)));

        assertEquals("Failed to save the item on the window's own thread", refused.getMessage());
        assertEquals("1,2,3", items());
    }

    @Test
    void laterWritesAreSavedAfterAFailedTransaction() throws SQLException {
        assertThrows(IllegalStateException.class, () -> database.transaction("Failed", connection -> {
            throw new IllegalStateException("stop");
        }));
        try (Statement statement = database.connection().createStatement()) {
            statement.executeUpdate("INSERT INTO item VALUES (4)");
        }

        assertEquals("1,2,3,4", items());
    }
}
