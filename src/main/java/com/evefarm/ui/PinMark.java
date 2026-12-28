package com.evefarm.ui;

import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;

record PinMark(Color color, Color edge) implements Icon {

    static final int WIDTH = 15;
    static final int HEIGHT = 22;
    private static final double HEAD = WIDTH / 2.0;
    private static final double HOLE = 2.5;
    private static final int MARGIN = 2;

    static Rectangle2D area(double x, double tip) {
        return new Rectangle2D.Double(x - HEAD, tip - HEIGHT, WIDTH, HEIGHT);
    }

    static Rectangle2D head(double x, double tip) {
        return new Rectangle2D.Double(x - HEAD, tip - HEIGHT, WIDTH, WIDTH);
    }

    static Shape shape(double x, double tip) {
        double half = Math.toDegrees(Math.acos(HEAD / (HEIGHT - HEAD)));
        Path2D shape = new Path2D.Double(new Arc2D.Double(x - HEAD, tip - HEIGHT, WIDTH, WIDTH, half - 90,
                360 - 2 * half, Arc2D.OPEN));
        shape.lineTo(x, tip);
        shape.closePath();
        return shape;
    }

    void paint(Graphics2D g, double x, double tip) {
        Shape shape = shape(x, tip);
        g.setColor(edge);
        g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
        g.setColor(color);
        g.fill(shape);
        g.setColor(edge);
        g.fill(new Ellipse2D.Double(x - HOLE, tip - HEIGHT + HEAD - HOLE, 2 * HOLE, 2 * HOLE));
    }

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        paint(g, x + getIconWidth() / 2.0, y + (double) MARGIN + HEIGHT);
        g.dispose();
    }

    @Override
    public int getIconWidth() {
        return WIDTH + 2 * MARGIN;
    }

    @Override
    public int getIconHeight() {
        return HEIGHT + 2 * MARGIN;
    }
}
