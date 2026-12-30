package com.evefarm.ui;

import com.evefarm.ui.scale.Scale;
import com.evefarm.util.Text;

import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.SwingConstants;

import static com.evefarm.ui.scale.Scale.px;

final class WrappedLabel {

    static JLabel of(String text, int width, Icon icon) {
        JLabel label = new JLabel("", icon, SwingConstants.LEADING);
        Scale.follow(label, "text", () -> label.setText("<html><body style=\"width: " + px(width) + "px\">"
                + Text.escapeHtml(text) + "</body></html>"));
        return label;
    }

    private WrappedLabel() {
    }
}
