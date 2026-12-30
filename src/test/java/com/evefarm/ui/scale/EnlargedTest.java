package com.evefarm.ui.scale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JPanel;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;

import static com.evefarm.ui.scale.ScaledLook.scale;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith(ScaledLook.class)
class EnlargedTest {

    private static final String LONG_NAME = "Jita IV - Moon 4 - Caldari Navy Assembly Plant";

    @Test
    void aDrawingIsMeasuredAsItIsAt100() {
        JPanel part = Scale.drawnElsewhere(new JPanel());
        Enlarged drawing = new Enlarged(part);
        part.setSize(300, 201);
        float font = drawing.font().getSize2D();
        assertEquals(new Dimension(300, 201), drawing.size());

        scale(200);
        assertEquals(new Dimension(150, 100), drawing.size());
        assertEquals(100.5, drawing.height(), 1e-6);
        assertEquals(new Point2D.Double(10, 5.5), drawing.at(new Point(20, 11)));
        assertEquals(new Rectangle(10, 5, 50, 31), drawing.at(new Rectangle(20, 10, 100, 61)));
        assertEquals(font, drawing.font().getSize2D(), 0.5);
    }

    @Test
    void aTextIsAsWideAsItIsShownWhenEnlarged() {
        Enlarged drawing = new Enlarged(Scale.drawnElsewhere(new JPanel()));
        Font font = drawing.font();
        FontMetrics usual = drawing.part().getFontMetrics(font);
        assertSame(usual, drawing.metrics(font));

        scale(150);
        Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, usual.getFontRenderContext().getAntiAliasingHint());
        g.scale(1.5, 1.5);
        FontMetrics shown = g.getFontMetrics(font);
        FontMetrics measured = drawing.metrics(font);
        assertEquals(1.5, measured.getFontRenderContext().getTransform().getScaleX());
        assertEquals(shown.stringWidth(LONG_NAME), measured.stringWidth(LONG_NAME), 1);
    }
}
