package com.evefarm.ui.scale;

import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.RootPaneContainer;
import java.awt.Dimension;
import java.awt.Window;
import java.util.function.IntSupplier;

import static com.evefarm.ui.scale.Scale.px;

public final class Sizes {

    public static void prefer(JComponent part, int width, int height) {
        Scale.follow(part, "preferred", () -> part.setPreferredSize(Scale.size(width, height)));
    }

    public static void least(JComponent part, int width, int height) {
        Scale.follow(part, "least", () -> part.setMinimumSize(Scale.size(width, height)));
    }

    public static <W extends Window & RootPaneContainer> void prefer(W window, int width, int height) {
        Scale.follow(window.getRootPane(), "preferred", () -> window.setPreferredSize(Scale.size(width, height)));
    }

    public static <W extends Window & RootPaneContainer> void least(W window, int width, int height) {
        Scale.follow(window.getRootPane(), "least", () -> window.setMinimumSize(Scale.size(width, height)));
    }

    public static void fix(JComponent part, int width, int height) {
        prefer(part, width, height);
        least(part, width, height);
        Scale.follow(part, "most", () -> part.setMaximumSize(Scale.size(width, height)));
    }

    public static void preferWidth(JComponent part, int width) {
        measureWidth(part, () -> px(width));
    }

    public static void measureWidth(JComponent part, IntSupplier pixels) {
        Scale.follow(part, "preferred", () -> {
            part.setPreferredSize(null);
            part.setPreferredSize(new Dimension(pixels.getAsInt(), part.getPreferredSize().height));
        });
    }

    // the text asks for the height it needs at this width
    public static void wrap(JTextArea area, IntSupplier pixels) {
        Scale.follow(area, "wrapped", () -> area.setSize(pixels.getAsInt(), Short.MAX_VALUE));
    }

    public static void leastWidth(JComponent part, int width) {
        Scale.follow(part, "least",
                () -> part.setMinimumSize(new Dimension(px(width), part.getPreferredSize().height)));
    }

    public static void rows(JTable table, int height) {
        Scale.follow(table, "rows", () -> table.setRowHeight(px(height)));
    }

    public static void step(JScrollPane pane, int pixels) {
        Scale.follow(pane, "step", () -> pane.getVerticalScrollBar().setUnitIncrement(px(pixels)));
    }

    private Sizes() {
    }
}
