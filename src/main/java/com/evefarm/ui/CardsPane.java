package com.evefarm.ui;

import com.evefarm.ui.scale.Borders;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.List;

final class CardsPane extends JScrollPane {

    private static final int GAP = 12;

    private final JPanel cards = new JPanel(new ResponsiveGrid(GAP));
    private final EmptyHint hint = EmptyHint.alone();

    CardsPane() {
        cards.setOpaque(false);
        hint.setMinimumSize(new Dimension());
        hint.setVisible(false);
        FillViewportPanel content = new FillViewportPanel(new BorderLayout());
        content.setBorder(Borders.empty(6, GAP, GAP, GAP));
        content.add(cards, BorderLayout.NORTH);
        content.add(hint, BorderLayout.CENTER);
        setViewportView(content);
        setBorder(BorderFactory.createEmptyBorder());
    }

    void showCards(List<JComponent> shown, String emptyText) {
        cards.removeAll();
        shown.forEach(cards::add);
        if (shown.isEmpty()) {
            hint.say(emptyText);
        }
        cards.setVisible(!shown.isEmpty());
        hint.setVisible(shown.isEmpty());
        cards.revalidate();
        cards.repaint();
    }
}
