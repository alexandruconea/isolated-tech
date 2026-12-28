package com.evefarm.ui;

import org.jfree.chart.axis.AxisState;
import org.jfree.chart.axis.Tick;
import org.jfree.chart.ui.RectangleEdge;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IskAxisTest {

    private static long labels(int height) {
        IskAxis axis = new IskAxis();
        axis.setRange(0, 415_000_000_000d);
        Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
        List<?> ticks = axis.refreshTicks(g, new AxisState(), new Rectangle2D.Double(40, 0, 900, height),
                RectangleEdge.LEFT);
        g.dispose();
        return ticks.stream().filter(tick -> !((Tick) tick).getText().isEmpty()).count();
    }

    @ParameterizedTest
    @ValueSource(ints = {250, 600, 1000, 2100, 4000})
    void theScaleStaysEasyToReadAtAnyHeight(int height) {
        long labels = labels(height);

        assertTrue(labels >= 4 && labels <= 24, labels + " labels on " + height + " pixels");
    }

    @Test
    void theBottomCanBeKeptForSomethingElse() {
        IskAxis axis = new IskAxis();
        axis.setRange(0, 100);
        Rectangle2D area = new Rectangle2D.Double(40, 10, 900, 500);
        axis.useOnlyTheTop(0.8);

        assertEquals(new Rectangle2D.Double(40, 10, 900, 400), axis.used(area));
        assertEquals(410, axis.valueToJava2D(0, area, RectangleEdge.LEFT), 1e-6);
        assertEquals(10, axis.valueToJava2D(100, area, RectangleEdge.LEFT), 1e-6);
        assertEquals(50, axis.java2DToValue(210, area, RectangleEdge.LEFT), 1e-6);
    }

    @Test
    void theLabelsAreShortAmountsOfIsk() {
        assertEquals("380B", new IskAxis().getNumberFormatOverride().format(380_000_000_000d));
    }
}
