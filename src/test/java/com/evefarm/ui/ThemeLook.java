package com.evefarm.ui;

import com.formdev.flatlaf.FlatLaf;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import javax.swing.JComponent;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.IntStream;

abstract class ThemeLook implements BeforeEachCallback, AfterEachCallback {

    static final Color BEHIND = Color.MAGENTA;

    private static final String THEMES = "com.evefarm.ui.theme";
    private static final String ANIMATION = "flatlaf.animation";
    private static final double EASY_TO_READ = 4.5;

    private final Supplier<LookAndFeel> theme;
    private LookAndFeel ofTheOtherTests;

    ThemeLook(Supplier<LookAndFeel> theme) {
        this.theme = theme;
    }

    @Override
    public void beforeEach(ExtensionContext context) throws Exception {
        ofTheOtherTests = UIManager.getLookAndFeel();
        System.setProperty(ANIMATION, "false");
        FlatLaf.registerCustomDefaultsSource(THEMES);
        install(theme.get());
    }

    @Override
    public void afterEach(ExtensionContext context) throws Exception {
        FlatLaf.unregisterCustomDefaultsSource(THEMES);
        install(ofTheOtherTests);
        System.clearProperty(ANIMATION);
    }

    private static void install(LookAndFeel look) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel(look);
            } catch (UnsupportedLookAndFeelException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    static BufferedImage picture(JComponent component, int width, int height) {
        component.setSize(width, height);
        layOut(component);
        return picture(component);
    }

    static void layOut(Container parent) {
        parent.doLayout();
        for (Component child : parent.getComponents()) {
            if (child instanceof Container container) {
                layOut(container);
            }
        }
    }

    static BufferedImage picture(JComponent component) {
        BufferedImage picture = new BufferedImage(component.getWidth(), component.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        g.setColor(BEHIND);
        g.fillRect(0, 0, picture.getWidth(), picture.getHeight());
        component.paint(g);
        g.dispose();
        return picture;
    }

    static boolean isPainted(BufferedImage picture, int x, int y) {
        return picture.getRGB(x, y) != BEHIND.getRGB();
    }

    static int light(BufferedImage picture, int x, int y) {
        return light(new Color(picture.getRGB(x, y)));
    }

    static int light(Color color) {
        return color.getRed() + color.getGreen() + color.getBlue();
    }

    static long greenIn(BufferedImage picture, Rectangle area) {
        return IntStream.of(picture.getRGB(area.x, area.y, area.width, area.height, null, 0, area.width))
                .mapToLong(pixel -> pixel >> 8 & 0xFF).sum();
    }

    static double brightness(Color color) {
        double sum = 0;
        double[] weights = {0.2126, 0.7152, 0.0722};
        float[] parts = color.getRGBColorComponents(null);
        for (int i = 0; i < parts.length; i++) {
            sum += weights[i] * (parts[i] <= 0.04045 ? parts[i] / 12.92 : Math.pow((parts[i] + 0.055) / 1.055, 2.4));
        }
        return sum;
    }

    private static double contrast(String text, String ground) {
        double one = brightness(UIManager.getColor(text));
        double other = brightness(UIManager.getColor(ground));
        return (Math.max(one, other) + 0.05) / (Math.min(one, other) + 0.05);
    }

    static List<String> hardToRead(Map<String, String> groundOfEachText) {
        return groundOfEachText.entrySet().stream()
                .filter(text -> contrast(text.getKey(), text.getValue()) < EASY_TO_READ)
                .map(text -> text.getKey() + " on " + text.getValue()).sorted().toList();
    }
}
