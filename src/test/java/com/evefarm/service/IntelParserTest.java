package com.evefarm.service;

import com.evefarm.model.StarMapFixture;
import com.evefarm.model.StarSystem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IntelParserTest {

    private final IntelParser parser = new IntelParser(StarMapFixture.newEden(), Map.of("rifter", "Rifter",
            "sabre", "Sabre", "stabber", "Stabber", "stabber fleet issue", "Stabber Fleet Issue"));

    private static List<String> names(IntelParser.Mention mention) {
        return mention.systems().stream().map(StarSystem::name).toList();
    }

    @Test
    void readsTheSystemTheShipsAndHowManyMore() {
        IntelParser.Mention mention = parser.parse("Some Pilot  Perimeter*  Stabber Fleet Issue, rifter +2");

        assertEquals(List.of("Perimeter"), names(mention));
        assertEquals(List.of("Stabber Fleet Issue", "Rifter"), mention.ships());
        assertEquals(2, mention.plus());
        assertFalse(mention.clear());
        assertFalse(mention.question());
    }

    @Test
    void theSystemAGateLeadsToIsNotWhereTheHostileIs() {
        assertEquals(List.of("Perimeter"), names(parser.parse("Perimeter Rifter on the Jita gate")));
        assertEquals(List.of("Perimeter"), names(parser.parse("Perimeter Sabre gate to Jita")));
        assertEquals(List.of("Jita"), names(parser.parse("Jita gate camp")));
    }

    @Test
    void countsPlusWrittenEitherWay() {
        assertEquals(3, parser.parse("Jita 3+").plus());
        assertEquals(4, parser.parse("Jita + 4").plus());
        assertEquals(List.of("Jita"), names(parser.parse("Jita +11")));
    }

    @Test
    void aCodedSystemNameMayBeShortened() {
        assertEquals(List.of("1DQ1-A"), names(parser.parse("1dq Sabre")));
        assertEquals(List.of("1DQ1-A"), names(parser.parse("1DQ1-A clr")));
        assertEquals(List.of(), names(parser.parse("Per Sabre")));
    }

    @Test
    void aPlainWordIsASystemOnlyWithACapital() {
        assertEquals(List.of("Amarr", "Jita"), names(parser.parse("Amarr gate to Jita")));
        assertEquals(List.of(), names(parser.parse("an amarr ship")));
    }

    @Test
    void aSystemSaidNotToBeClearIsNotTakenAsClear() {
        assertFalse(parser.parse("Jita not clear").clear());
        assertFalse(parser.parse("Jita not yet clr").clear());
        assertFalse(parser.parse("Jita isn't clear yet").clear());
        assertFalse(parser.parse("Jita no clr").clear());
        assertTrue(parser.parse("Jita no visual, clr").clear());
    }

    @Test
    void knowsClearAndQuestions() {
        assertTrue(parser.parse("Jita Clear.").clear());
        assertTrue(parser.parse("Jita status?").question());
        assertTrue(parser.parse("status Jita").question());
        assertFalse(parser.parse("Jita nv").question());
    }
}
