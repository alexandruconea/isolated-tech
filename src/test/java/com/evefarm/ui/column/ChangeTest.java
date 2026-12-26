package com.evefarm.ui.column;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChangeTest {

    @Test
    void aChangeIsWrittenWithItsSign() {
        assertEquals("+3.2%", new Change(0.0321).toString());
        assertEquals("-12.0%", new Change(-0.12).toString());
        assertEquals("", new Change(null).toString());
    }

    @Test
    void inWordsItSaysWhichWayItWent() {
        assertEquals("up 3.2%", new Change(0.0321).inWords());
        assertEquals("down 12.0%", new Change(-0.12).inWords());
        assertEquals("unchanged", new Change(0.0004).inWords());
        assertEquals("", new Change(null).inWords());
    }

    @Test
    void whatRoundsToNothingIsNeitherAGainNorALoss() {
        assertTrue(new Change(0.01).isGain());
        assertTrue(new Change(-0.01).isLoss());
        assertFalse(new Change(0.0004).isGain() || new Change(-0.0004).isLoss());
        assertFalse(new Change(null).isGain() || new Change(null).isLoss());
    }

    @Test
    void unknownChangesSortBelowTheRest() {
        List<Change> changes = new ArrayList<>(List.of(new Change(0.5), new Change(null), new Change(-0.5)));
        changes.sort(null);
        assertEquals(List.of(new Change(null), new Change(-0.5), new Change(0.5)), changes);
    }
}
