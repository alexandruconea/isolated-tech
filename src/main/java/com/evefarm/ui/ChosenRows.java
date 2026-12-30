package com.evefarm.ui;

import com.evefarm.ui.base.Icons;

import javax.swing.JTable;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;

import static com.evefarm.ui.scale.Scale.px;

final class ChosenRows {

    static final int MARK = 2;

    static void mark(JTable table, Graphics g) {
        Rectangle shown = g.getClipBounds();
        int first = shown == null || shown.x >= px(MARK) ? -1 : table.rowAtPoint(new Point(0, Math.max(0, shown.y)));
        if (first < 0) {
            return;
        }
        g.setColor(Icons.accent());
        for (int row = first; row < table.getRowCount(); row++) {
            Rectangle place = table.getCellRect(row, 0, false);
            if (place.y >= shown.y + shown.height) {
                return;
            }
            if (table.isRowSelected(row)) {
                g.fillRect(0, place.y, px(MARK), place.height);
            }
        }
    }

    private ChosenRows() {
    }
}
