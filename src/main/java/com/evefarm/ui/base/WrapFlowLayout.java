package com.evefarm.ui.base;

import com.evefarm.ui.scale.Layouts;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;

public final class WrapFlowLayout extends Layouts.Flow {

    private static final double NARROWEST = 0.6;

    private final Component givingWay;
    private int requested = -1;
    private int plannedWidth;

    public WrapFlowLayout(int hgap, int vgap) {
        this(hgap, vgap, null);
    }

    public WrapFlowLayout(int hgap, int vgap, Component givingWay) {
        super(LEFT, hgap, vgap);
        this.givingWay = givingWay;
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        return sizeAt(target, target.getWidth());
    }

    private Dimension sizeAt(Container target, int width) {
        synchronized (target.getTreeLock()) {
            Dimension single = super.preferredLayoutSize(target);
            if (width <= 0 || single.width - roomToGive() <= width) {
                return single;
            }
            Insets insets = target.getInsets();
            int maxWidth = width - insets.left - insets.right - getHgap() * 2;
            int x = 0;
            int rowHeight = 0;
            int height = 0;
            int widest = 0;
            for (Component component : target.getComponents()) {
                if (!component.isVisible()) {
                    continue;
                }
                Dimension size = component.getPreferredSize();
                if (x > 0 && x + size.width > maxWidth) {
                    height += rowHeight + getVgap();
                    x = 0;
                    rowHeight = 0;
                }
                x += (x > 0 ? getHgap() : 0) + size.width;
                widest = Math.max(widest, x);
                rowHeight = Math.max(rowHeight, size.height);
            }
            height += rowHeight;
            return new Dimension(widest + insets.left + insets.right + getHgap() * 2,
                    height + insets.top + insets.bottom + getVgap() * 2);
        }
    }

    private int roomToGive() {
        return givingWay == null || !givingWay.isVisible() ? 0
                : (int) (givingWay.getPreferredSize().width * (1 - NARROWEST));
    }

    private void layOutOnOneLine(Container target, Dimension single) {
        Insets insets = target.getInsets();
        int top = insets.top + getVgap();
        int height = single.height - insets.top - insets.bottom - getVgap() * 2;
        int x = insets.left + getHgap();
        for (Component component : target.getComponents()) {
            if (component.isVisible()) {
                Dimension size = component.getPreferredSize();
                int width = component == givingWay ? size.width - (single.width - target.getWidth()) : size.width;
                component.setBounds(x, top + (height - size.height) / 2, width, size.height);
                x += width + getHgap();
            }
        }
    }

    public static JPanel group(Component... components) {
        JPanel group = new JPanel(Layouts.flow(LEFT, 6, 0));
        for (Component component : components) {
            group.add(component);
        }
        return group;
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        synchronized (target.getTreeLock()) {
            fit();
            Insets insets = target.getInsets();
            int widest = 0;
            for (Component component : target.getComponents()) {
                if (component.isVisible()) {
                    widest = Math.max(widest, component.getPreferredSize().width);
                }
            }
            return new Dimension(widest + insets.left + insets.right + getHgap() * 2,
                    preferredLayoutSize(target).height);
        }
    }

    @Override
    public void layoutContainer(Container target) {
        synchronized (target.getTreeLock()) {
            Dimension single = super.preferredLayoutSize(target);
            int missing = single.width - target.getWidth();
            if (missing > 0 && missing <= roomToGive()) {
                layOutOnOneLine(target, single);
            } else {
                super.layoutContainer(target);
            }
        }
        int needed = preferredLayoutSize(target).height;
        boolean planned = needed == sizeAt(target, plannedWidth).height;
        plannedWidth = target.getWidth();
        if (planned && needed == target.getHeight()) {
            requested = -1;
        } else if ((!planned || needed != requested) && target instanceof JComponent component) {
            requested = needed;
            SwingUtilities.invokeLater(component::revalidate);
        }
    }
}
