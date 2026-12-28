package com.evefarm.db.dao;

import com.evefarm.db.Database;
import org.junit.jupiter.api.Test;

import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QueriesTest {

    @Test
    void aLongListIsLookedUpInPartsWithoutLosingOrRepeatingAnything() {
        Database database = new Database(":memory:");
        database.transaction("Failed to save the items", connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE TABLE item(id INTEGER, kind TEXT)");
                statement.execute("INSERT INTO item VALUES (3, 'ore'), (700, 'ore'), (701, 'ice'), (1200, 'ore')");
            }
        });
        List<Integer> wanted = Stream.concat(IntStream.rangeClosed(1, 1_200).boxed(), Stream.of(3, 700)).toList();
        List<Integer> found = new ArrayList<>();

        Queries.eachOf(database, "SELECT id FROM item WHERE id IN (%s) AND kind = ?", "the items", wanted,
                (ps, index) -> ps.setString(index, "ore"), rs -> found.add(rs.getInt("id")));

        assertEquals(List.of(3, 700, 1_200), found);
    }
}
