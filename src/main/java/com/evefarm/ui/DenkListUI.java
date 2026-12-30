package com.evefarm.ui;

import com.evefarm.ui.base.Icons;
import com.formdev.flatlaf.ui.FlatListUI;

import javax.swing.JComponent;
import javax.swing.ListCellRenderer;
import javax.swing.ListModel;
import javax.swing.ListSelectionModel;
import javax.swing.plaf.ComponentUI;
import java.awt.Graphics;
import java.awt.Rectangle;

import static com.evefarm.ui.scale.Scale.px;

public final class DenkListUI extends FlatListUI {

    public static ComponentUI createUI(JComponent list) {
        return new DenkListUI();
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    protected void paintCell(Graphics g, int row, Rectangle place, ListCellRenderer renderer, ListModel model,
                             ListSelectionModel selection, int lead) {
        super.paintCell(g, row, place, renderer, model, selection, lead);
        if (list.isEnabled() && selection.isSelectedIndex(row)) {
            g.setColor(Icons.accent());
            g.fillRect(place.x, place.y, px(ChosenRows.MARK), place.height);
        }
    }
}
