package com.evefarm.ui;

import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Graphics;

final class TabBox {

    private static final String LINE = "TabbedPane.boxColor";
    private static final int SPACE = 5;

    static void spaceAround(JComponent strip) {
        if (UIManager.getColor(LINE) != null) {
            strip.setBorder(BorderFactory.createEmptyBorder(SPACE, 0, SPACE, 0));
        }
    }

    static void ofPage(JTabbedPane tabs) {
        tabs.putClientProperty(FlatClientProperties.STYLE_CLASS, "ofPage");
    }

    static void paint(Graphics g, int x, int y, int width, int height, boolean first) {
        Color line = UIManager.getColor(LINE);
        if (line == null) {
            return;
        }
        g.setColor(line);
        g.fillRect(x, y, width, 1);
        g.fillRect(x, y + height - 1, width, 1);
        g.fillRect(x + width - 1, y, 1, height);
        if (first) {
            g.fillRect(x, y, 1, height);
        }
    }

    private TabBox() {
    }
}
