package com.evefarm.ui;

import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.column.Change;
import com.evefarm.ui.column.TableStyler;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.JComponent;
import javax.swing.JTable;
import javax.swing.UIManager;
import javax.swing.table.TableCellRenderer;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;

import static com.evefarm.ui.scale.Scale.px;

final class ComparedPriceCells extends JComponent implements TableCellRenderer {

    private static final int GAP = 10;
    private static final String WIDEST = "+999.9%";

    private transient ComparedPrice shown;
    private boolean selected;

    static void install(JTable table) {
        table.setDefaultRenderer(ComparedPrice.class, new ComparedPriceCells());
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus,
                                                   int row, int column) {
        shown = value instanceof ComparedPrice price ? price : null;
        selected = isSelected;
        setBorder(UIManager.getBorder("Table.cellNoFocusBorder"));
        setFont(table.getFont());
        setForeground(isSelected ? table.getSelectionForeground() : table.getForeground());
        setBackground(isSelected ? table.getSelectionBackground() : TableStyler.rowBackground(table, row));
        setToolTipText(shown == null ? null : shown.toolTip());
        return this;
    }

    @Override
    public Dimension getPreferredSize() {
        Insets around = getInsets();
        FontMetrics metrics = getFontMetrics(getFont());
        int price = shown == null ? 0 : metrics.stringWidth(shown.toString());
        return new Dimension(around.left + price + (shown == null || shown.reference() ? 0
                : px(GAP) + metrics.stringWidth(WIDEST)) + around.right, metrics.getHeight() + px(2));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setColor(getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
        if (shown != null) {
            FlatUIUtils.setRenderingHints(g);
            g.setFont(getFont());
            FontMetrics metrics = g.getFontMetrics();
            int baseline = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
            int right = getWidth() - getInsets().right;
            if (!shown.reference()) {
                Change difference = shown.difference();
                String percent = difference.toString();
                g.setColor(selected ? getForeground() : !shown.trusted() ? UiColors.muted()
                        : TableStyler.colorOf(difference, UiColors.muted()));
                g.drawString(percent, right - metrics.stringWidth(percent), baseline);
                right -= metrics.stringWidth(WIDEST) + px(GAP);
            }
            String price = shown.toString();
            g.setColor(shown.trusted() || selected ? getForeground() : UiColors.muted());
            g.drawString(price, right - metrics.stringWidth(price), baseline);
        }
        g.dispose();
    }
}
