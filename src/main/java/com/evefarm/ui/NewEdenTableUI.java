package com.evefarm.ui;

import com.formdev.flatlaf.ui.FlatTableUI;

import javax.swing.JComponent;
import javax.swing.plaf.ComponentUI;
import java.awt.Graphics;

public final class NewEdenTableUI extends FlatTableUI {

    public static ComponentUI createUI(JComponent table) {
        return new NewEdenTableUI();
    }

    @Override
    public void update(Graphics g, JComponent component) {
        if (component.isOpaque() && WindowGround.matches(component)) {
            WindowGround.paintUnderRows(g, component);
            paint(g, component);
        } else {
            super.update(g, component);
        }
    }

    @Override
    public void paint(Graphics g, JComponent component) {
        super.paint(g, component);
        ChosenRows.mark(table, g);
    }
}
