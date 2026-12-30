package com.evefarm.ui.base;

import com.formdev.flatlaf.ui.FlatUIUtils;
import com.formdev.flatlaf.util.UIScale;

import javax.swing.Icon;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;

import static com.evefarm.ui.scale.Scale.px;

public interface Drawing extends Icon {

    int width();

    int height();

    void draw(Graphics2D g);

    @Override
    default int getIconWidth() {
        return px(width());
    }

    @Override
    default int getIconHeight() {
        return px(height());
    }

    @Override
    default void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        g.translate(x, y);
        UIScale.scaleGraphics(g);
        draw(g);
        g.dispose();
    }
}
