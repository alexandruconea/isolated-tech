package com.evefarm.ui.scale;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

// a part that draws everything as it is at 100%, enlarged as a whole
public record Enlarged(Component part) {

    public double width() {
        return Scale.at100((double) part.getWidth());
    }

    public double height() {
        return Scale.at100((double) part.getHeight());
    }

    public Dimension size() {
        return new Dimension((int) width(), (int) height());
    }

    public Point2D at(Point pixel) {
        return new Point2D.Double(Scale.at100((double) pixel.x), Scale.at100((double) pixel.y));
    }

    public Rectangle at(Rectangle pixels) {
        return new Rectangle2D.Double(Scale.at100((double) pixels.x), Scale.at100((double) pixels.y),
                Scale.at100((double) pixels.width), Scale.at100((double) pixels.height)).getBounds();
    }

    public Font font() {
        return Scale.at100(part.getFont());
    }

    public FontMetrics metrics(Font font) {
        FontMetrics usual = part.getFontMetrics(font);
        if (Scale.factor() == 1) {
            return usual;
        }
        FontRenderContext shown = usual.getFontRenderContext();
        Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
        try {
            g.setTransform(shown.getTransform());
            g.scale(Scale.factor(), Scale.factor());
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, shown.getAntiAliasingHint());
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, shown.getFractionalMetricsHint());
            return g.getFontMetrics(font);
        } finally {
            g.dispose();
        }
    }
}
