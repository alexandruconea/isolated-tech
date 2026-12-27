package com.evefarm.util;

import com.fasterxml.jackson.core.type.TypeReference;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JsonTest {

    private record Ship(int id, String name, List<String> crew, Double price) {
    }

    @Test
    void whatIsWrittenIsReadBackAsItWas() {
        Ship rifter = new Ship(587, "Rifter \"Ă\"", List.of("Malpais", "Legate"), null);

        assertEquals(rifter, Json.read(Json.write(rifter), Ship.class, "the ship"));
        assertEquals(Map.of(587L, List.of(rifter)), Json.read(Json.write(Map.of(587L, List.of(rifter))),
                new TypeReference<Map<Long, List<Ship>>>() {
                }, "the ships"));
    }

    @Test
    void aTextThatLooksLikeAPageIsShownAsText() {
        Ship ship = Json.read("""
                {"id": 1, "name": "<html><img src=x>", "crew": ["<HTML>", "a <html>", null]}
                """, Ship.class, "the ship");

        assertEquals(" <html><img src=x>", ship.name(), "Swing draws a text that starts with <html> as a page");
        assertEquals(" <HTML>", ship.crew().get(0));
        assertEquals("a <html>", ship.crew().get(1));
        assertNull(ship.crew().get(2));
    }

    @Test
    void somethingElseThanJsonSaysWhatCouldNotBeRead() {
        assertEquals("Failed to parse the ship", assertThrows(IllegalStateException.class,
                () -> Json.read("<!DOCTYPE html>", Ship.class, "the ship")).getMessage());
        assertEquals("Failed to parse the ships", assertThrows(IllegalStateException.class,
                () -> Json.read("[{\"id\": \"x\"}]", new TypeReference<List<Ship>>() {
                }, "the ships")).getMessage());
        assertEquals("Failed to parse the answer", assertThrows(IllegalStateException.class,
                () -> Json.tree("{\"open\": ", "the answer")).getMessage());
    }

    @Test
    void theErrorOfAnAnswerIsFoundOnlyWhereThereIsOne() {
        assertEquals("Token is expired", Json.errorIn("{\"error\": \"Token is expired\"}"));
        assertEquals("", Json.errorIn("{\"name\": \"Rifter\"}"));
        assertEquals("", Json.errorIn("[1, 2]"));
        assertEquals("", Json.errorIn("Bad gateway"));
        assertEquals("", Json.errorIn(" "));
        assertEquals("", Json.errorIn(null));
    }

    @Test
    void aTreeLetsAnswersOfDifferentShapesBeRead() {
        assertEquals(12, Json.tree("{\"tick\": {\"seconds\": 12}}", "the answer").path("tick").path("seconds").asInt());
    }
}
