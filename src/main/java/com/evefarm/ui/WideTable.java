package com.evefarm.ui;

import javax.swing.JTable;

class WideTable extends JTable {

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return getParent() == null || getPreferredSize().width < getParent().getWidth();
    }
}
