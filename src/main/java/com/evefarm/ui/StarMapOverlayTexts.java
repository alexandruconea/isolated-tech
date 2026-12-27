package com.evefarm.ui;

import com.evefarm.ui.base.UiColors;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

final class StarMapOverlayTexts {

    private static final int KEPT = 500;
    private static final BasicStroke HALO = new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    private record Text(String text, Font font, Color color, double pixels) {
    }

    private record Picture(BufferedImage image, int left, int top) {
    }

    private final Map<Text, Picture> pictures = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Text, Picture> eldest) {
            return size() > KEPT;
        }
    };

    void write(Graphics2D g, String text, Font font, Color color, double x, double y) {
        AffineTransform transform = g.getTransform();
        double pixels = transform.getScaleX();
        Picture picture = pictures.computeIfAbsent(new Text(text, font, color, pixels), wanted -> draw(wanted, g));
        g.setTransform(new AffineTransform());
        g.drawImage(picture.image(), (int) Math.round(x * pixels) + picture.left(),
                (int) Math.round(y * pixels) + picture.top(), null);
        g.setTransform(transform);
    }

    private static Picture draw(Text wanted, Graphics2D like) {
        AffineTransform scaled = AffineTransform.getScaleInstance(wanted.pixels(), wanted.pixels());
        Shape letters = wanted.font().createGlyphVector(like.getFontRenderContext(), wanted.text()).getOutline();
        Rectangle area = scaled.createTransformedShape(HALO.createStrokedShape(letters)).getBounds();
        area.grow(1, 1);
        BufferedImage image = new BufferedImage(area.width, area.height, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        g.setRenderingHints(like.getRenderingHints());
        g.translate(-area.x, -area.y);
        g.transform(scaled);
        g.setStroke(HALO);
        g.setColor(UiColors.withAlpha(Color.BLACK, 185 * wanted.color().getAlpha() / 255));
        g.draw(letters);
        g.setFont(wanted.font());
        g.setColor(wanted.color());
        g.drawString(wanted.text(), 0, 0);
        g.dispose();
        return new Picture(image, area.x, area.y);
    }
}
