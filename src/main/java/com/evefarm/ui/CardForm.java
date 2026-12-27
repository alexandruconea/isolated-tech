package com.evefarm.ui;

import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.UiColors;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

final class CardForm extends JPanel {

    CardForm() {
        super(new GridBagLayout());
        setOpaque(false);
    }

    static JPanel heading(String title, JComponent... after) {
        JPanel heading = new JPanel();
        heading.setLayout(new BoxLayout(heading, BoxLayout.X_AXIS));
        heading.setOpaque(false);
        heading.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0),
                        BorderFactory.createMatteBorder(1, 0, 0, 0, IndustryResultCard.faintLine())),
                BorderFactory.createEmptyBorder(8, 0, 0, 0)));
        heading.add(Titles.section(title));
        for (JComponent component : after) {
            heading.add(Box.createHorizontalStrut(8));
            heading.add(component);
        }
        heading.add(Box.createHorizontalGlue());
        return heading;
    }

    void field(String label, JComponent component, int row, int width) {
        if (!component.isPreferredSizeSet()) {
            if (component instanceof JComboBox<?> combo) {
                ComboSizing.options(combo);
            } else if (component instanceof JSpinner || component instanceof JTextField) {
                ComboSizing.input(component);
            }
        }
        place(UiColors.mutedLabel(label), 0, row, 1);
        place(component, 1, row, width);
    }

    void place(JComponent component, int column, int row, int width) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = column;
        c.gridy = row;
        c.gridwidth = width;
        c.anchor = GridBagConstraints.WEST;
        c.fill = fillsItsCell(component) ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
        c.insets = new Insets(4, 0, 4, 10);
        add(component, c);
    }

    private static boolean fillsItsCell(JComponent component) {
        return component instanceof JComboBox || component instanceof JTextField || component instanceof JPanel;
    }

    JPanel section(String title) {
        GridBagConstraints rest = new GridBagConstraints();
        rest.gridx = 99;
        rest.gridy = 0;
        rest.weightx = 1;
        add(Box.createHorizontalGlue(), rest);
        CardPanel card = new CardPanel(new BorderLayout());
        card.add(this, BorderLayout.NORTH);
        JPanel section = new JPanel(new BorderLayout(0, 6)) {
            @Override
            public Dimension getMinimumSize() {
                return getPreferredSize();
            }
        };
        section.add(Titles.section(title), BorderLayout.NORTH);
        section.add(card, BorderLayout.CENTER);
        return section;
    }
}
