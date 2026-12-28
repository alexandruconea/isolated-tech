package com.evefarm.ui;

import javax.swing.JViewport;
import java.awt.LayoutManager;

final class FillViewportPanel extends ScrolledPanel {

    FillViewportPanel(LayoutManager layout) {
        super(layout);
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return getParent() instanceof JViewport viewport && viewport.getWidth() >= getMinimumSize().width;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return getParent() instanceof JViewport viewport && viewport.getHeight() > getPreferredSize().height;
    }
}
