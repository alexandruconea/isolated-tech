package com.evefarm.ui;

import com.evefarm.ui.scale.Borders;

import javax.swing.Icon;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Graphics;

final class StarMapNotice extends JPanel {

    private static final int SHOWN_MILLIS = 8_000;

    private final TileLine line = new TileLine(null, "", "");
    private final Timer leaving = new Timer(SHOWN_MILLIS, e -> leave());

    StarMapNotice() {
        super(new BorderLayout());
        setOpaque(false);
        setBorder(Borders.empty(4, 8, 4, 12));
        add(line);
        leaving.setRepeats(false);
        setVisible(false);
    }

    void say(Icon picture, String title, String detail) {
        line.show(picture, title, detail);
        setVisible(true);
        leaving.restart();
        revalidate();
        repaint();
    }

    void leave() {
        leaving.stop();
        setVisible(false);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        StarMapCard.paintUnder(this, graphics);
    }
}
