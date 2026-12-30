package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.Sizes;

import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import static com.evefarm.ui.scale.Scale.px;

final class ResizableSide extends JPanel {

    private static final int EDGE = 8;

    private final int narrowest;
    private int wanted;

    ResizableSide(JComponent content, int narrowest, SettingsDao settingsDao, String key) {
        super(new BorderLayout());
        this.narrowest = narrowest;
        wanted = settingsDao.getInt(key, 0) > 0 ? Scale.shown(settingsDao.getInt(key, 0)) : px(narrowest);
        Scale.onChange(this, "width", grown -> wanted = (int) Math.round(wanted * grown));
        add(content, BorderLayout.CENTER);
        add(edge(() -> settingsDao.set(key, String.valueOf(Scale.kept(wanted)))), BorderLayout.WEST);
    }

    private JComponent edge(Runnable remember) {
        MouseAdapter drag = new MouseAdapter() {

            private int right;

            @Override
            public void mousePressed(MouseEvent e) {
                right = e.getXOnScreen() + fitting(wanted);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                wanted = fitting(right - e.getXOnScreen());
                revalidate();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                remember.run();
            }
        };
        JPanel edge = new JPanel();
        Sizes.prefer(edge, EDGE, 0);
        edge.setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));
        edge.setToolTipText("Drag to make this side wider");
        edge.addMouseListener(drag);
        edge.addMouseMotionListener(drag);
        return edge;
    }

    private int fitting(int width) {
        Container page = getParent();
        int spare = Math.max(0, page.getWidth() - page.getMinimumSize().width);
        return Math.clamp(width, px(narrowest), px(narrowest) + spare);
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(px(narrowest) + px(EDGE), super.getMinimumSize().height);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(fitting(wanted) + px(EDGE), super.getPreferredSize().height);
    }
}
