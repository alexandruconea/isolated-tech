package com.evefarm.ui.scale;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComponent;
import java.awt.Dimension;
import java.awt.Font;
import java.util.function.DoubleConsumer;

// every size in the app is written as it is at 100% and becomes pixels here
public final class Scale {

    public static int px(int size) {
        return UIScale.scale(size);
    }

    public static float px(float size) {
        return UIScale.scale(size);
    }

    public static double px(double size) {
        return size * factor();
    }

    public static Dimension size(int width, int height) {
        return new Dimension(px(width), px(height));
    }

    // lines stay thin: they grow only by whole pixels
    public static int thin(int width) {
        return width == 0 ? 0 : Math.max(1, UIScale.scale2(width));
    }

    public static int at100(int pixels) {
        return UIScale.unscale(pixels);
    }

    public static double at100(double pixels) {
        return pixels / factor();
    }

    public static Font at100(Font font) {
        return factor() == 1 ? font : font.deriveFont((float) at100(font.getSize2D()));
    }

    // what the user drags is kept as it is before the app is enlarged
    public static int kept(int pixels) {
        return Math.round(pixels / UIScale.getZoomFactor());
    }

    public static int shown(int kept) {
        return Math.round(kept * UIScale.getZoomFactor());
    }

    public static double factor() {
        return UIScale.getUserScaleFactor();
    }

    // sets a size that Swing keeps, now and again after every change of the scale
    public static void follow(JComponent part, String what, Runnable set) {
        set.run();
        Followers.add(part, what, grown -> set.run());
    }

    public static void onChange(JComponent part, String what, DoubleConsumer grown) {
        Followers.add(part, what, grown);
    }

    // for what is drawn without being in a window, like the row of a list: it changes with the windows
    public static <T extends JComponent> T drawnElsewhere(T part) {
        Followers.add(part);
        return part;
    }

    private Scale() {
    }
}
