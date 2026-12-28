package com.evefarm.ui.base;

import javax.swing.JLabel;
import javax.swing.UIManager;
import java.awt.Color;

public final class UiColors {

    public static Color themed(String key, Color fallback) {
        Color color = UIManager.getColor(key);
        return color != null ? color : fallback;
    }

    public static Color muted() {
        return themed("Label.disabledForeground", Color.GRAY);
    }

    public static Color danger() {
        return themed("Actions.Red", new Color(0xDB5860));
    }

    public static Color warning() {
        return themed("Actions.Yellow", new Color(0xE0A800));
    }

    public static Color success() {
        return themed("Actions.Green", new Color(0x59A869));
    }

    public static Color separator() {
        return themed("Separator.foreground", Color.LIGHT_GRAY);
    }

    public static Color blend(Color color, Color background, double share) {
        return new Color(
                (int) Math.round(color.getRed() * share + background.getRed() * (1 - share)),
                (int) Math.round(color.getGreen() * share + background.getGreen() * (1 - share)),
                (int) Math.round(color.getBlue() * share + background.getBlue() * (1 - share)));
    }

    public static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    public static JLabel mutedLabel(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(muted());
        return label;
    }

    private UiColors() {
    }
}
