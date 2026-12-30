package com.evefarm.ui.scale;

import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.Rectangle;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScreensTest {

    private static final Rectangle SCREEN = new Rectangle(1920, 40, 1920, 1040);

    @Test
    void aWindowGrowsAroundItsMiddle() {
        assertEquals(new Rectangle(2300, 250, 800, 600),
                Screens.placed(new Rectangle(2500, 400, 400, 300), new Dimension(800, 600), SCREEN));
    }

    @Test
    void aWindowThatGrowsStaysOnItsScreen() {
        assertEquals(new Rectangle(1920, 40, 800, 600),
                Screens.placed(new Rectangle(1930, 50, 400, 300), new Dimension(800, 600), SCREEN));
        assertEquals(new Rectangle(3040, 480, 800, 600),
                Screens.placed(new Rectangle(3400, 760, 400, 300), new Dimension(800, 600), SCREEN));
    }

    @Test
    void aWindowIsNeverLargerThanItsScreen() {
        assertEquals(SCREEN, Screens.placed(new Rectangle(2500, 400, 1200, 800), new Dimension(2400, 1600), SCREEN));
    }
}
