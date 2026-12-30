package com.evefarm.ui;

import com.evefarm.ui.base.Shapes;

import javax.swing.JComponent;
import java.awt.Dimension;
import java.awt.Graphics;

import static com.evefarm.ui.scale.Scale.px;

final class BarGap extends JComponent {

    private static final int WIDTH = 12;

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(px(WIDTH), 0);
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(px(WIDTH), Short.MAX_VALUE);
    }

    @Override
    protected void paintComponent(Graphics g) {
        if (Shapes.cutCorners()) {
            BarLine.paintBetweenGroups(this, g);
        }
    }
}
