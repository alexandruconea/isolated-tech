package com.evefarm.ui;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.column.TableStyler;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.JComponent;
import javax.swing.JTable;
import javax.swing.table.TableCellRenderer;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.List;

import static com.evefarm.ui.scale.Scale.px;

final class OreFoundCells extends JComponent implements TableCellRenderer {

    private static final int EDGE = 4;
    private static final int GAP = 4;
    private static final int PADDING = 6;
    private static final int ARC = 8;
    private static final double FILL = 0.2;

    private transient OreFound found = new OreFound(List.of());

    static void install(JTable table) {
        table.setDefaultRenderer(OreFound.class, new OreFoundCells());
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus,
                                                   int row, int column) {
        found = value instanceof OreFound places ? places : new OreFound(List.of());
        setFont(table.getFont());
        setForeground(isSelected ? table.getSelectionForeground() : table.getForeground());
        setBackground(isSelected ? table.getSelectionBackground() : TableStyler.rowBackground(table, row));
        setToolTipText(found.toolTip());
        return this;
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(getFont());
        int width = 2 * px(EDGE);
        for (Space space : found.spaces()) {
            width += metrics.stringWidth(found.mark(space)) + 2 * px(PADDING) + px(GAP);
        }
        return new Dimension(width, metrics.getHeight() + px(4));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setColor(getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
        FlatUIUtils.setRenderingHints(g);
        FontMetrics metrics = g.getFontMetrics(getFont());
        g.setFont(getFont());
        int height = metrics.getHeight() + px(2);
        int top = (getHeight() - height) / 2;
        int x = px(EDGE);
        for (Space space : found.spaces()) {
            String mark = found.mark(space);
            int width = metrics.stringWidth(mark) + 2 * px(PADDING);
            Color color = colorOf(space);
            g.setColor(UiColors.blend(color, getBackground(), FILL));
            g.fill(Shapes.box(x, top, width, height, ARC));
            g.setColor(UiColors.blend(color, getForeground(), 0.75));
            g.drawString(mark, x + px(PADDING), top + px(1) + metrics.getAscent());
            x += width + px(GAP);
        }
        g.dispose();
    }

    static Color colorOf(Space space) {
        StarMapColors colors = StarMapColors.ofTheme();
        return switch (space) {
            case HIGH -> colors.security(0.8);
            case LOW -> colors.security(0.4);
            case NULL -> colors.security(0.1);
            case WORMHOLE -> colors.hue(StarMapColors.VIOLET);
            case POCHVEN -> colors.hue(StarMapColors.AQUA);
        };
    }
}
