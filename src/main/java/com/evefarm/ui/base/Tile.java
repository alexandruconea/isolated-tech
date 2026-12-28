package com.evefarm.ui.base;

import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

public class Tile extends JPanel {

    public static final int ARC = 10;

    private Color color;

    public Tile(LayoutManager layout) {
        super(layout);
        setOpaque(false);
    }

    public static Tile open(LayoutManager layout) {
        Tile tile = new Tile(layout);
        tile.fill(opened(tile));
        return tile;
    }

    public static Color pointed(Component on) {
        return tint(on, 0.05);
    }

    public static Color opened(Component on) {
        return tint(on, 0.07);
    }

    public static Color pointedInOpened(Component on) {
        return tint(on, 0.13);
    }

    public static Color chosen(Component on) {
        return UiColors.themed("Tile.chosenBackground", UiColors.blend(Icons.accent(), on.getBackground(), 0.22));
    }

    private static Color tint(Component on, double share) {
        return UiColors.blend(on.getForeground(), on.getBackground(), share);
    }

    public void fill(Color newColor) {
        color = newColor;
        repaint();
    }

    public void fill(Color resting, Color pointed, JComponent under) {
        fill(resting);
        under.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                fill(pointed);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                fill(resting);
            }
        });
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (color != null) {
            paint(graphics, color, 0, 0, getWidth(), getHeight());
        }
    }

    public static void paint(Graphics graphics, Color color, int x, int y, int width, int height) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        g.setColor(color);
        g.fill(Shapes.box(x, y, width, height, ARC));
        g.dispose();
    }
}
