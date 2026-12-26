package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class TableColumnStateDaoTest {

    private Database database;
    private TableColumnStateDao dao;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        dao = new TableColumnStateDao(database);
    }

    @Test
    void theColumnsOfATableAreReadWhileTheDatabaseIsBusy() {
        dao.save("contracts", List.of("info", "title"));
        dao.saveWidths("contracts", Map.of("title", 240));

        synchronized (database) {
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
                assertEquals(Optional.of(List.of("info", "title")), dao.find("contracts"));
                assertEquals(Map.of("title", 240), dao.findWidths("contracts"));
            });
        }
    }

    @Test
    void columnsThatCannotBeReadCountAsNotSaved() throws SQLException {
        Database broken = new Database(":memory:");
        MigrationRunner.run(broken);
        try (Statement statement = broken.connection().createStatement()) {
            statement.execute("INSERT INTO table_column_state(panel_key, columns_json) VALUES ('contracts', '[oops')");
            statement.execute("INSERT INTO table_column_width(table_key, widths_json) VALUES ('contracts', 'null')");
        }

        TableColumnStateDao columns = new TableColumnStateDao(broken);

        assertEquals(Optional.empty(), columns.find("contracts"));
        assertEquals(Map.of(), columns.findWidths("contracts"));
        broken.close();
    }

    @Test
    void eachTableKeepsItsOwnColumnWidths() {
        dao.saveWidths("contracts", Map.of("title", 240, "status", 90));
        dao.saveWidths("journal", Map.of("amount", 120));

        assertEquals(Map.of("title", 240, "status", 90), dao.findWidths("contracts"));
        assertEquals(Map.of("amount", 120), dao.findWidths("journal"));
        assertEquals(Map.of(), dao.findWidths("assets"));
    }

    @Test
    void savingWidthsAgainReplacesThemAndClearingForgetsThem() {
        dao.saveWidths("contracts", Map.of("title", 240, "status", 90));
        dao.saveWidths("contracts", Map.of("title", 180));

        assertEquals(Map.of("title", 180), dao.findWidths("contracts"));

        dao.clearWidths("contracts");

        assertEquals(Map.of(), dao.findWidths("contracts"));
    }

    @Test
    void widthsDoNotTouchTheChosenColumns() {
        dao.save("contracts", List.of("info", "title"));
        dao.saveWidths("contracts", Map.of("title", 240));
        dao.clearWidths("contracts");

        assertEquals(Optional.of(List.of("info", "title")), dao.find("contracts"));
    }
}
