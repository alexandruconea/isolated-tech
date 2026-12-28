package com.evefarm.ui;

import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Dimension;

final class SameHeightPanel extends JPanel {

    private SameHeightPanel other;

    SameHeightPanel(JComponent content) {
        super(new BorderLayout());
        add(content, BorderLayout.NORTH);
    }

    static void join(SameHeightPanel one, SameHeightPanel two) {
        one.other = two;
        two.other = one;
    }

    @Override
    public Dimension getPreferredSize() {
        Dimension size = super.getPreferredSize();
        return other == null ? size : new Dimension(size.width, Math.max(size.height, other.heightOfItsOwn()));
    }

    private int heightOfItsOwn() {
        return super.getPreferredSize().height;
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (other != null && other.isValid()) {
            other.invalidate();
        }
    }
}
