package com.evefarm.ui;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.List;

// two tables beside each other start at the same height, whichever has more above it
final class SameTop {

    private static final class Side {

        private final JComponent above;
        private final JComponent table;
        private int added;

        private Side(JComponent above, JComponent table) {
            this.above = above;
            this.table = table;
        }

        // what is above says how high it wants to be, since the last change may not be laid out yet
        private int top(Component in) {
            int top = above.getPreferredSize().height - added - above.getHeight();
            for (Component part = table; part != in; part = part.getParent()) {
                top += part.getParent() instanceof JViewport ? 0 : part.getY();
            }
            return top;
        }

        private void lower(int by) {
            if (by != added) {
                added = by;
                above.setBorder(BorderFactory.createEmptyBorder(0, 0, by, 0));
            }
        }
    }

    private final JComponent in;
    private final List<Side> sides;

    private SameTop(JComponent in, List<Side> sides) {
        this.in = in;
        this.sides = sides;
    }

    // the parts above the tables must have no border of their own
    static void of(JComponent in, JComponent aboveOne, JComponent one, JComponent aboveOther, JComponent other) {
        SameTop tables = new SameTop(in, List.of(new Side(aboveOne, one), new Side(aboveOther, other)));
        for (Side side : tables.sides) {
            side.above.addComponentListener(new ComponentAdapter() {
                @Override
                public void componentResized(ComponentEvent e) {
                    tables.level();
                }
            });
            side.table.addHierarchyListener(e -> SwingUtilities.invokeLater(tables::level));
        }
    }

    private void level() {
        if (sides.stream().allMatch(side -> in.isAncestorOf(side.table) && side.table.getHeight() > 0)) {
            int lowest = sides.stream().mapToInt(side -> side.top(in)).max().orElse(0);
            sides.forEach(side -> side.lower(lowest - side.top(in)));
        } else {
            sides.forEach(side -> side.lower(0));
        }
    }
}
