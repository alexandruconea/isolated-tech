package com.evefarm.ui;

import com.evefarm.ui.scale.Fonts;

import javax.swing.BorderFactory;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import javax.swing.text.DefaultCaret;
import java.awt.Color;
import java.awt.Insets;

final class TextAreaStyler {

    static void informational(JTextArea area) {
        common(area);
        area.setFocusable(false);
        ((DefaultCaret) area.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
        area.setOpaque(false);
        area.setBorder(BorderFactory.createEmptyBorder());
    }

    static void scrollable(JTextArea area) {
        common(area);
        area.setMargin(new Insets(6, 8, 6, 8));
    }

    private static void common(JTextArea area) {
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        Fonts.ofLabels(area);
        Color foreground = UIManager.getColor("Label.foreground");
        if (foreground != null) {
            area.setForeground(foreground);
        }
    }

    private TextAreaStyler() {
    }
}
