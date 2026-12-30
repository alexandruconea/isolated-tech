package com.evefarm.ui;

import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.UiColors;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Shape;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.IntConsumer;

import static com.evefarm.ui.scale.Scale.px;
import static com.evefarm.ui.scale.Scale.thin;

final class LevelPicker extends JComponent {

    private static final int SQUARE = 13;
    private static final int GAP = 3;
    private static final int EDGE = 3;
    private static final int ARC = 4;

    private final IntConsumer onPicked;
    private int most;
    private int level;
    private Integer pointed;

    LevelPicker(int most, IntConsumer onPicked) {
        this.most = most;
        this.onPicked = onPicked;
        setFocusable(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        Clicks.each(this, this::levelAt, clicked -> pick(afterClick(clicked)));
        MouseAdapter pointer = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                pointAt(levelAt(e.getPoint()));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                pointAt(null);
            }
        };
        addMouseListener(pointer);
        addMouseMotionListener(pointer);
        addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                repaint();
            }

            @Override
            public void focusLost(FocusEvent e) {
                repaint();
            }
        });
        key("LEFT", -1);
        key("RIGHT", 1);
    }

    private void key(String key, int step) {
        getInputMap().put(KeyStroke.getKeyStroke(key), key);
        getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                pick(Math.clamp(level + step, 0, most));
            }
        });
    }

    private void pointAt(Integer square) {
        pointed = square;
        repaint();
    }

    private Integer levelAt(Point point) {
        int square = Math.floorDiv(point.x - px(EDGE), px(SQUARE) + px(GAP)) + 1;
        return square >= 1 && square <= most ? square : null;
    }

    private int afterClick(int square) {
        return square == level ? level - 1 : square;
    }

    private void pick(int newLevel) {
        if (newLevel != level) {
            show(newLevel, most);
            onPicked.accept(newLevel);
        }
    }

    void show(int newLevel, int newMost) {
        level = Math.min(newLevel, newMost);
        if (newMost != most) {
            most = newMost;
            revalidate();
        }
        repaint();
    }

    int level() {
        return level;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(most * (px(SQUARE) + px(GAP)) - px(GAP) + 2 * px(EDGE), px(SQUARE) + 2 * px(EDGE));
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        Color accent = Icons.accent();
        Color back = getParent() == null ? getBackground() : getParent().getBackground();
        int next = pointed == null ? level : afterClick(pointed);
        int side = px(SQUARE);
        int thin = thin(1);
        double top = (getHeight() - side) / 2.0;
        g.setStroke(Shapes.thinLine());
        for (int square = 1; square <= most; square++) {
            double left = px(EDGE) + (square - 1) * (side + px(GAP));
            Shape shape = Shapes.cell(left + thin / 2.0, top + thin / 2.0, side - thin, side - thin, ARC);
            boolean had = square <= level;
            boolean gets = square <= next;
            if (had || gets) {
                g.setColor(had && gets ? accent : UiColors.blend(accent, back, 0.4));
                g.fill(shape);
            }
            g.setColor(had || gets ? accent : UiColors.muted());
            g.draw(shape);
        }
        if (isFocusOwner()) {
            g.setColor(UiColors.blend(accent, back, 0.5));
            g.draw(Shapes.cell(thin / 2.0, top - px(EDGE) + thin / 2.0, getPreferredSize().width - thin,
                    side + 2 * px(EDGE) - thin, 2 * ARC));
        }
        g.dispose();
    }
}
