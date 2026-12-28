package com.evefarm.ui;

import com.evefarm.ui.column.TableStyler;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.Icon;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Stroke;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.List;

record Sparkline(List<Double> values) implements Icon {

    private static final int WIDTH = 84;
    private static final int HEIGHT = 20;
    private static final int EDGE = 4;
    private static final double DOT = 5;
    private static final Stroke STROKE = new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    static void install(JTable table) {
        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int column) {
                super.getTableCellRendererComponent(t, null, isSelected, false, row, column);
                setIcon(value instanceof Sparkline line ? line : null);
                if (!isSelected) {
                    setBackground(TableStyler.rowBackground(t, row));
                }
                return this;
            }
        };
        renderer.setHorizontalAlignment(SwingConstants.CENTER);
        table.setDefaultRenderer(Sparkline.class, renderer);
    }

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        if (values.isEmpty()) {
            return;
        }
        double lowest = values.stream().mapToDouble(Double::doubleValue).min().orElse(0);
        double highest = values.stream().mapToDouble(Double::doubleValue).max().orElse(0);
        double wide = WIDTH - 2.0 * EDGE;
        double high = HEIGHT - 2.0 * EDGE;
        Path2D line = new Path2D.Double();
        double lastX = 0;
        double lastY = 0;
        for (int i = 0; i < values.size(); i++) {
            lastX = x + EDGE + (values.size() == 1 ? wide : wide * i / (values.size() - 1));
            lastY = y + EDGE + (highest > lowest ? high * (highest - values.get(i)) / (highest - lowest) : high / 2);
            if (i == 0) {
                line.moveTo(lastX, lastY);
            } else {
                line.lineTo(lastX, lastY);
            }
        }
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        Color color = PriceLayer.PRICE.color();
        g.setColor(color);
        g.setStroke(STROKE);
        g.draw(line);
        g.fill(new Ellipse2D.Double(lastX - DOT / 2, lastY - DOT / 2, DOT, DOT));
        g.dispose();
    }

    @Override
    public int getIconWidth() {
        return WIDTH;
    }

    @Override
    public int getIconHeight() {
        return HEIGHT;
    }
}
