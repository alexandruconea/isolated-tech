package com.evefarm.ui.base;

import com.evefarm.ui.scale.Layouts;

import javax.swing.JButton;
import javax.swing.JPanel;

public final class ButtonSizing {

    public static JPanel row(int gap, JButton... buttons) {
        JPanel panel = new JPanel(Layouts.grid(1, buttons.length, gap, 0));
        panel.setOpaque(false);
        for (JButton button : buttons) {
            panel.add(button);
        }
        return panel;
    }

    public static JPanel column(int gap, JButton... buttons) {
        JPanel panel = new JPanel(Layouts.grid(buttons.length, 1, 0, gap));
        panel.setOpaque(false);
        for (JButton button : buttons) {
            panel.add(button);
        }
        return panel;
    }

    private ButtonSizing() {
    }
}
