package com.evefarm.ui;

import com.evefarm.ui.base.Tile;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.util.Text;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.List;

final class Figures extends JPanel {

    record Figure(String label, String value, String note, String toolTip, Color color) {

        Figure(String label, String value, String note, String toolTip) {
            this(label, value, note, toolTip, null);
        }
    }

    private transient List<Figure> figures = List.of();
    private boolean compact;

    Figures() {
        super(new WrapFlowLayout(8, 4));
        setOpaque(false);
    }

    void setCompact(boolean nowCompact) {
        if (compact != nowCompact) {
            compact = nowCompact;
            show(figures);
        }
    }

    static String isk(double value) {
        return Text.count(Math.round(value)) + " ISK";
    }

    void show(List<Figure> newFigures) {
        figures = newFigures;
        removeAll();
        figures.forEach(figure -> add(compact ? line(figure) : tile(figure)));
        revalidate();
        repaint();
    }

    private static Tile line(Figure figure) {
        Tile tile = Tile.open(Layouts.border(8, 0));
        tile.setBorder(Borders.empty(4, 10, 4, 10));
        tile.add(UiColors.mutedLabel(figure.label()), BorderLayout.WEST);
        tile.add(colored(Titles.bold(new JLabel(figure.value())), figure), BorderLayout.CENTER);
        tile.setToolTipText(figure.note().isEmpty() ? figure.toolTip() : figure.value() + ", " + figure.note() + "\n"
                + figure.toolTip());
        return tile;
    }

    private static JLabel colored(JLabel value, Figure figure) {
        if (figure.color() != null) {
            value.setForeground(figure.color());
        }
        return value;
    }

    private static Tile tile(Figure figure) {
        JLabel value = colored(Titles.headline(new JLabel(figure.value())), figure);
        Tile tile = Tile.open(Layouts.border(0, 2));
        tile.setBorder(Borders.empty(8, 14, 8, 14));
        tile.add(UiColors.mutedLabel(figure.label()), BorderLayout.NORTH);
        tile.add(value, BorderLayout.CENTER);
        tile.add(UiColors.mutedLabel(figure.note().isEmpty() ? " " : figure.note()), BorderLayout.SOUTH);
        tile.setToolTipText(figure.toolTip());
        return tile;
    }
}
