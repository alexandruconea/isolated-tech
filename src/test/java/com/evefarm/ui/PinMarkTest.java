package com.evefarm.ui;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PinMarkTest {

    private static final PinMark RED = new PinMark(Color.RED, Color.WHITE);

    @Test
    void aPinHasItsPointOnThePlaceItMarksAndItsHeadAboveIt() {
        Shape pin = PinMark.shape(100, 200);

        assertTrue(pin.contains(100, 198.5));
        assertFalse(pin.contains(100, 200.5));
        assertFalse(pin.contains(103, 198));
        assertTrue(pin.contains(94, 185.5) && pin.contains(106, 185.5));
        assertFalse(pin.contains(92, 185.5) || pin.contains(108, 185.5));
        Rectangle2D area = PinMark.area(100, 200);
        assertEquals(new Rectangle2D.Double(92.5, 178, 15, 22), area);
        assertTrue(area.contains(pin.getBounds2D().getCenterX(), pin.getBounds2D().getCenterY()));
        assertEquals(area.getHeight(), pin.getBounds2D().getHeight(), 0.1);
        assertEquals(area.getWidth(), pin.getBounds2D().getWidth(), 0.1);
        assertEquals(new Rectangle2D.Double(92.5, 178, 15, 15), PinMark.head(100, 200));
    }

    @Test
    void asAnIconAPinIsPaintedWholeInItsColorAroundAHole() {
        BufferedImage picture = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();

        RED.paintIcon(null, g, 10, 5);
        g.dispose();

        int middle = 10 + RED.getIconWidth() / 2;
        int head = 5 + 2 + 7;
        assertEquals(Color.WHITE.getRGB(), picture.getRGB(middle, head));
        for (int away : new int[] {-5, 5}) {
            assertEquals(Color.RED.getRGB(), picture.getRGB(middle + away, head));
            assertEquals(Color.RED.getRGB(), picture.getRGB(middle, head + away));
        }
        for (int x = 0; x < 40; x++) {
            for (int y = 0; y < 40; y++) {
                boolean inside = x >= 10 && x < 10 + RED.getIconWidth() && y >= 5 && y < 5 + RED.getIconHeight();
                assertTrue(inside || picture.getRGB(x, y) == Color.BLACK.getRGB(), "painted at " + x + ", " + y);
            }
        }
    }
}
