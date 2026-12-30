package com.evefarm.ui;

import com.evefarm.ui.base.Drawing;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Sizes;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.Timer;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.time.Instant;

import static com.evefarm.ui.scale.Scale.px;

final class UpdateButton extends JButton {

    private static final int ICON_SIZE = 20;
    private static final Icon IDLE = FontAwesome.bar("arrows-rotate", ICON_SIZE);

    private final DataUpdater updater;
    private final Timer spin = new Timer(40, e -> turn());
    private final Timer countdown = new Timer(1000, e -> refresh());
    private int angle;

    UpdateButton(DataUpdater updater) {
        this.updater = updater;
        show(IDLE);
        setForeground(UIManager.getColor("Menu.foreground"));
        setFocusable(false);
        setRolloverEnabled(true);
        putClientProperty("JButton.buttonType", "toolBarButton");
        if (!(UIManager.getLookAndFeel() instanceof FlatLaf)) {
            setContentAreaFilled(false);
            setBorderPainted(false);
        }
        Sizes.fix(this, 34, 30);
        addActionListener(e -> updater.update(updater.readyKeys(Instant.now()), false));
        updater.addListener(this::refresh);
        countdown.start();
        refresh();
    }

    @Override
    protected void paintComponent(Graphics g) {
        if (!isContentAreaFilled() && isEnabled() && getModel().isRollover()) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(0, 0, 0, getModel().isPressed() ? 34 : 18));
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), px(8), px(8));
            g2.dispose();
        }
        super.paintComponent(g);
    }

    private void show(Icon icon) {
        setIcon(icon);
        setDisabledIcon(icon);
    }

    private void turn() {
        angle = (angle + 12) % 360;
        repaint();
    }

    private void refresh() {
        Instant now = Instant.now();
        boolean busy = updater.busy();
        if (busy != spin.isRunning()) {
            if (busy) {
                spin.start();
                show(new Turning());
            } else {
                spin.stop();
                angle = 0;
                show(IDLE);
            }
        }
        setEnabled(!busy && !updater.readyKeys(now).isEmpty());
        String tip = updater.status(now);
        if (!tip.equals(getToolTipText())) {
            setToolTipText(tip);
            Point mouse = getMousePosition();
            if (mouse != null) {
                ToolTipManager.sharedInstance().mouseMoved(new MouseEvent(this, MouseEvent.MOUSE_MOVED,
                        System.currentTimeMillis(), 0, mouse.x, mouse.y, 0, false));
            }
        }
    }

    private final class Turning implements Drawing {

        @Override
        public void draw(Graphics2D g) {
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Color accent = Icons.accent();
            g.setColor(UiColors.withAlpha(accent, 60));
            g.draw(new Ellipse2D.Double(2.5, 2.5, 15, 15));
            g.setColor(accent);
            g.draw(new Arc2D.Double(2.5, 2.5, 15, 15, 90 - angle, 110, Arc2D.OPEN));
        }

        @Override
        public int width() {
            return ICON_SIZE;
        }

        @Override
        public int height() {
            return ICON_SIZE;
        }
    }
}
