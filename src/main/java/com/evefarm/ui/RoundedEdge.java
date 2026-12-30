package com.evefarm.ui;

import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.Tile;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.border.AbstractBorder;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;

final class RoundedEdge extends AbstractBorder {

    private final Color line;

    RoundedEdge(Color line) {
        this.line = line;
    }

    @Override
    public Insets getBorderInsets(Component component, Insets insets) {
        insets.set(0, 0, 0, 0);
        return insets;
    }

    @Override
    public void paintBorder(Component component, Graphics graphics, int x, int y, int width, int height) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        Path2D corners = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        corners.append(new Rectangle2D.Double(x, y, width, height), false);
        corners.append(Shapes.box(x, y, width, height, Tile.ARC), false);
        g.setColor(component.getParent().getBackground());
        g.fill(corners);
        g.setColor(line);
        g.setStroke(Shapes.thinLine());
        g.draw(Shapes.edge(x, y, width, height, Tile.ARC));
        g.dispose();
    }
}
