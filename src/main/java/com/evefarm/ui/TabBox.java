package com.evefarm.ui;

import com.evefarm.ui.scale.Borders;
import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Graphics;

import static com.evefarm.ui.scale.Scale.thin;

final class TabBox {

    private static final String LINE = "TabbedPane.boxColor";
    private static final int SPACE = 5;

    static void spaceAround(JComponent strip) {
        if (UIManager.getColor(LINE) != null) {
            strip.setBorder(Borders.empty(SPACE, 0, SPACE, 0));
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
        int thin = thin(1);
        g.fillRect(x, y, width, thin);
        g.fillRect(x, y + height - thin, width, thin);
        g.fillRect(x + width - thin, y, thin, height);
        if (first) {
            g.fillRect(x, y, thin, height);
        }
    }

    private TabBox() {
    }
}
