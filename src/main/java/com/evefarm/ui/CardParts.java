package com.evefarm.ui;

import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Sizes;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.Insets;

import static com.evefarm.ui.scale.Scale.px;

final class CardParts {

    static final int GAP = 8;

    static JPanel row(JComponent west, JComponent center, JComponent east) {
        JPanel row = transparent(new JPanel(Layouts.border(GAP, 0)));
        if (west != null) {
            row.add(west, BorderLayout.WEST);
        }
        row.add(center, BorderLayout.CENTER);
        if (east != null) {
            row.add(east, BorderLayout.EAST);
        }
        return row;
    }

    static JLabel clipped(String text) {
        JLabel label = new ClippedLabel();
        label.setText(text);
        shrinkable(label);
        return label;
    }

    static void shrinkable(JLabel label) {
        Sizes.leastWidth(label, 0);
    }

    static JLabel muted(JLabel label) {
        label.setForeground(UiColors.muted());
        return label;
    }

    static JPanel transparent(JPanel panel) {
        panel.setOpaque(false);
        return panel;
    }

    static final class Column extends JPanel {

        private final GridBagConstraints constraints = new GridBagConstraints();

        Column() {
            super(Layouts.gridBag());
            setOpaque(false);
            constraints.gridx = 0;
            constraints.weightx = 1;
            constraints.fill = GridBagConstraints.HORIZONTAL;
        }

        void stack(JComponent part, int gapAbove) {
            constraints.insets = new Insets(gapAbove, 0, 0, 0);
            add(part, constraints);
        }
    }

    static final class FixedWidth extends JPanel {

        private final int width;

        FixedWidth(JComponent card, int width) {
            super(new BorderLayout());
            this.width = width;
            setOpaque(false);
            add(card);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(px(width), super.getPreferredSize().height);
        }
    }

    private CardParts() {
    }
}
