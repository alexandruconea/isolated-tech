package com.evefarm.ui.scale;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridBagLayoutInfo;
import java.awt.GridLayout;
import java.awt.Insets;

import static com.evefarm.ui.scale.Scale.px;

public final class Layouts {

    public static BorderLayout border(int across, int down) {
        return new Edges(across, down);
    }

    public static FlowLayout flow(int side, int across, int down) {
        return new Flow(side, across, down);
    }

    public static GridLayout grid(int rows, int columns, int across, int down) {
        return new Grid(rows, columns, across, down);
    }

    public static GridBagLayout gridBag() {
        return new Bag();
    }

    private static final class Edges extends BorderLayout {

        private final int across;
        private final int down;

        private Edges(int across, int down) {
            this.across = across;
            this.down = down;
        }

        private void fit() {
            setHgap(px(across));
            setVgap(px(down));
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            fit();
            return super.minimumLayoutSize(target);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            fit();
            return super.preferredLayoutSize(target);
        }

        @Override
        public void layoutContainer(Container target) {
            fit();
            super.layoutContainer(target);
        }
    }

    public static class Flow extends FlowLayout {

        private final int across;
        private final int down;

        protected Flow(int side, int across, int down) {
            super(side);
            this.across = across;
            this.down = down;
        }

        protected final void fit() {
            setHgap(px(across));
            setVgap(px(down));
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            fit();
            return super.minimumLayoutSize(target);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            fit();
            return super.preferredLayoutSize(target);
        }

        @Override
        public void layoutContainer(Container target) {
            fit();
            super.layoutContainer(target);
        }
    }

    private static final class Grid extends GridLayout {

        private final int across;
        private final int down;

        private Grid(int rows, int columns, int across, int down) {
            super(rows, columns);
            this.across = across;
            this.down = down;
        }

        private void fit() {
            setHgap(px(across));
            setVgap(px(down));
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            fit();
            return super.minimumLayoutSize(parent);
        }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            fit();
            return super.preferredLayoutSize(parent);
        }

        @Override
        public void layoutContainer(Container parent) {
            fit();
            super.layoutContainer(parent);
        }
    }

    private static final class Bag extends GridBagLayout {

        @Override
        public void setConstraints(Component part, GridBagConstraints wanted) {
            super.setConstraints(part, wanted);
            GridBagConstraints kept = comptable.get(part);
            if (!(kept.insets instanceof Around)) {
                kept.insets = new Around(kept.insets);
            }
        }

        @Override
        protected GridBagLayoutInfo getLayoutInfo(Container parent, int size) {
            comptable.values().forEach(kept -> ((Around) kept.insets).fit());
            return super.getLayoutInfo(parent, size);
        }
    }

    private static final class Around extends Insets {

        private final Insets at100;

        private Around(Insets at100) {
            super(at100.top, at100.left, at100.bottom, at100.right);
            this.at100 = at100;
        }

        private void fit() {
            set(px(at100.top), px(at100.left), px(at100.bottom), px(at100.right));
        }
    }

    private Layouts() {
    }
}
