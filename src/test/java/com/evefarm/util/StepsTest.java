package com.evefarm.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StepsTest {

    private final Steps<String> steps = new Steps<>("one");

    @Test
    void atTheBeginningThereIsNowhereToGoBack() {
        steps.undo();
        steps.redo();

        assertEquals("one", steps.now());
        assertFalse(steps.canUndo());
        assertFalse(steps.canRedo());
    }

    @Test
    void itGoesBackAndForthOneStepAtATime() {
        assertTrue(steps.go("two"));
        assertTrue(steps.go("three"));
        steps.undo();
        assertEquals("two", steps.now());
        steps.undo();
        assertEquals("one", steps.now());
        assertFalse(steps.canUndo());
        steps.redo();
        steps.redo();
        assertEquals("three", steps.now());
        assertFalse(steps.canRedo());
    }

    @Test
    void aNewStepForgetsWhatWasUndone() {
        steps.go("two");
        steps.undo();
        steps.go("other");

        assertFalse(steps.canRedo());
        steps.undo();
        assertEquals("one", steps.now());
    }

    @Test
    void theSameAgainIsNoStep() {
        steps.go("two");
        steps.undo();

        assertFalse(steps.go("one"));
        assertFalse(steps.canUndo());
        assertTrue(steps.canRedo());
    }
}
