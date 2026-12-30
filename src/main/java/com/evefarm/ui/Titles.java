package com.evefarm.ui;

import com.evefarm.ui.scale.Fonts;

import javax.swing.JComponent;
import javax.swing.JLabel;
import java.awt.Font;

import static com.evefarm.ui.scale.Scale.px;

final class Titles {

    private static final float HEADLINE_GROWTH = 3f;
    private static final float FIGURE_GROWTH = 8f;

    static JLabel section(String text) {
        return bold(new JLabel(text));
    }

    static <T extends JComponent> T bold(T component) {
        return grown(component, 0);
    }

    static JLabel headline(JLabel label) {
        return grown(label, HEADLINE_GROWTH);
    }

    static JLabel figure(JLabel label) {
        return grown(label, FIGURE_GROWTH);
    }

    private static <T extends JComponent> T grown(T component, float growth) {
        Fonts.follow(component, font -> font.deriveFont(Font.BOLD, font.getSize2D() + px(growth)));
        return component;
    }

    private Titles() {
    }
}
