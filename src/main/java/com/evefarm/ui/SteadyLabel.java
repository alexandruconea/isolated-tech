package com.evefarm.ui;

import javax.swing.JLabel;
import java.awt.Dimension;
import java.awt.Insets;

final class SteadyLabel extends JLabel {

    private final String widest;

    SteadyLabel(String widest) {
        this.widest = widest;
    }

    @Override
    public Dimension getPreferredSize() {
        Dimension size = super.getPreferredSize();
        Insets around = getInsets();
        size.width = Math.max(size.width,
                around.left + getFontMetrics(getFont()).stringWidth(widest) + around.right);
        return size;
    }
}
