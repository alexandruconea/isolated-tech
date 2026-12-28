package com.evefarm.ui;

import com.formdev.flatlaf.ui.FlatTableUI;

import javax.swing.JComponent;
import javax.swing.plaf.ComponentUI;
import java.awt.Graphics;

public final class DenkTableUI extends FlatTableUI {

    public static ComponentUI createUI(JComponent table) {
        return new DenkTableUI();
    }

    @Override
    public void paint(Graphics g, JComponent component) {
        super.paint(g, component);
        ChosenRows.mark(table, g);
    }
}
