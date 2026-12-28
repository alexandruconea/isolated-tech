package com.evefarm.ui;

import com.formdev.flatlaf.ui.FlatTabbedPaneUI;

import javax.swing.JComponent;
import javax.swing.plaf.ComponentUI;
import java.awt.Graphics;

public final class DenkTabbedPaneUI extends FlatTabbedPaneUI {

    public static ComponentUI createUI(JComponent tabs) {
        return new DenkTabbedPaneUI();
    }

    @Override
    protected void paintTabBorder(Graphics g, int tabPlacement, int tab, int x, int y, int width, int height,
                                  boolean isSelected) {
        TabBox.paint(g, x, y, width, height, x == rects[0].x);
    }
}
