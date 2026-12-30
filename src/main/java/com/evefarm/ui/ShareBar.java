package com.evefarm.ui;

import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Sizes;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.Locale;
import java.util.function.Supplier;

import static com.evefarm.ui.scale.Scale.px;

final class ShareBar extends JComponent {

    private static final int THICKNESS = 6;
    private static final int SHORTEST = 60;
    private static final int TRACK_ALPHA = 24;
    private static final double SMALLEST_NAMED = 0.0005;

    private final double share;
    private final transient Supplier<Color> color;

    ShareBar(double share) {
        this(share, Icons::accent);
    }

    ShareBar(double share, Supplier<Color> color) {
        this.share = share;
        this.color = color;
        Sizes.prefer(this, SHORTEST, THICKNESS);
        Sizes.least(this, SHORTEST, THICKNESS);
    }

    static String text(double share) {
        if (share <= 0) {
            return "";
        }
        return share < SMALLEST_NAMED ? "<0.1%" : String.format(Locale.US, "%.1f%%", share * 100);
    }

    static double filled(double share, double width) {
        return share <= 0 ? 0 : Math.min(width, Math.max(px(THICKNESS), share * width));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        double y = (getHeight() - px(THICKNESS)) / 2.0;
        double width = filled(share, getWidth());
        paint(g, UiColors.withAlpha(getForeground(), TRACK_ALPHA), y, getWidth());
        if (Shapes.cutCorners()) {
            Glow.bar(g, color.get(), y, width, px(THICKNESS));
        } else {
            paint(g, color.get(), y, width);
        }
        g.dispose();
    }

    private static void paint(Graphics2D g, Color color, double y, double width) {
        g.setColor(color);
        g.fill(Shapes.cell(0, y, width, px(THICKNESS), THICKNESS));
    }
}
