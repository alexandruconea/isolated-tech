package com.evefarm.ui;

import com.evefarm.ui.base.UiColors;
import org.junit.jupiter.api.Test;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StarMapOverlayTextsTest {

    private static final int WIDTH = 240;
    private static final int HEIGHT = 90;
    private static final String NAME = "Jita gypq 0.9";
    private static final Font PLAIN = new Font(Font.DIALOG, Font.PLAIN, 12);
    private static final Font BOLD = PLAIN.deriveFont(Font.BOLD, 18f);
    private static final Color INK = StarMapOverlayScene.INK;
    private static final Color PALE = UiColors.withAlpha(StarMapOverlayScene.QUIET, 120);

    private final StarMapOverlayTexts texts = new StarMapOverlayTexts();

    private static int[] pixels(double scale, Consumer<Graphics2D> painting) {
        BufferedImage image = new BufferedImage((int) (WIDTH * scale), (int) (HEIGHT * scale),
                BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.scale(scale, scale);
        painting.accept(g);
        g.dispose();
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private static void letterByLetter(Graphics2D g, Font font, Color color, float x, float y) {
        g.setFont(font);
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(UiColors.withAlpha(Color.BLACK, 185 * color.getAlpha() / 255));
        g.draw(font.createGlyphVector(g.getFontRenderContext(), NAME).getOutline(x, y));
        g.setColor(color);
        g.drawString(NAME, x, y);
    }

    private static int apart(int[] some, int[] others) {
        return IntStream.range(0, some.length).map(i -> Math.max(Math.abs((some[i] >>> 24) - (others[i] >>> 24)),
                Math.abs((some[i] >> 8 & 255) * (some[i] >>> 24) - (others[i] >> 8 & 255) * (others[i] >>> 24)) / 255))
                .max().orElseThrow();
    }

    @Test
    void aKeptTextLooksAsIfItWasWrittenLetterByLetter() {
        for (double scale : new double[] {1, 1.25, 1.5, 2, 1}) {
            for (Font font : new Font[] {PLAIN, BOLD}) {
                for (Color color : new Color[] {INK, PALE}) {
                    int[] written = pixels(scale, g -> letterByLetter(g, font, color, 20, 40));

                    int[] kept = pixels(scale, g -> texts.write(g, NAME, font, color, 20, 40));

                    assertTrue(apart(written, kept) <= 3, font + " " + color + " at " + scale);
                }
            }
        }
    }

    @Test
    void whatWasSetBeforeATextStaysSet() {
        int[] square = pixels(1.5, g -> g.fillRect(100, 60, 10, 10));

        int[] after = pixels(1.5, g -> {
            texts.write(g, " ", PLAIN, INK, 20, 40);
            g.fillRect(100, 60, 10, 10);
        });

        assertArrayEquals(square, after);
    }

    @Test
    void aTextMovesByWholePixels() {
        int[] here = pixels(1.5, g -> texts.write(g, NAME, PLAIN, INK, 20, 40));

        assertArrayEquals(here, pixels(1.5, g -> texts.write(g, NAME, PLAIN, INK, 20.2, 39.8)));
        int[] beside = pixels(1.5, g -> texts.write(g, NAME, PLAIN, INK, 20 + 1 / 1.5, 40));
        int width = (int) (WIDTH * 1.5);
        assertEquals(0, IntStream.range(0, here.length).filter(i -> i % width > 0)
                .filter(i -> here[i - 1] != beside[i]).count());
    }
}
