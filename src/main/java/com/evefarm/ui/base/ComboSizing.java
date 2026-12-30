package com.evefarm.ui.base;

import com.evefarm.ui.scale.Scale;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import java.awt.Dimension;

import static com.evefarm.ui.scale.Scale.px;

public final class ComboSizing {

    public static final int NAME_WIDTH = 220;
    private static final int SLACK = 12;
    private static final String PROBE = "Character Name";

    public static void names(JComboBox<?> combo) {
        fix(combo, NAME_WIDTH);
    }

    public static void options(JComboBox<?> combo) {
        if (combo.isPreferredSizeSet()) {
            fix(combo, Scale.at100(combo.getPreferredSize().width) + SLACK);
            return;
        }
        Scale.follow(combo, "size", () -> {
            combo.setPreferredSize(null);
            set(combo, combo.getPreferredSize().width + px(SLACK));
        });
    }

    public static void input(JComponent component) {
        fix(component, Scale.at100(component.getPreferredSize().width));
    }

    public static void fix(JComponent component, int width) {
        Scale.follow(component, "size", () -> set(component, px(width)));
    }

    private static void set(JComponent component, int pixels) {
        Dimension size = new Dimension(pixels, height());
        component.setPreferredSize(size);
        component.setMaximumSize(size);
    }

    public static int height() {
        JComboBox<String> plain = new JComboBox<>(new String[]{PROBE});
        JComboBox<String> marked = new JComboBox<>(new String[]{PROBE});
        marked.setRenderer(MainCharacterMarks.comboRenderer(() -> PROBE));
        return Math.max(plain.getPreferredSize().height, marked.getPreferredSize().height);
    }

    private ComboSizing() {
    }
}
