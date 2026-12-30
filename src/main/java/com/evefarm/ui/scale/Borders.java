package com.evefarm.ui.scale;

import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.border.MatteBorder;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Insets;

import static com.evefarm.ui.scale.Scale.px;
import static com.evefarm.ui.scale.Scale.thin;

public final class Borders {

    public static Border empty(int top, int left, int bottom, int right) {
        return new Empty(top, left, bottom, right);
    }

    public static Border lines(int top, int left, int bottom, int right, Color color) {
        return new Lines(top, left, bottom, right, color);
    }

    public static Border frame(Color color) {
        return new Frame(color);
    }

    private static final class Empty extends EmptyBorder {

        private Empty(int top, int left, int bottom, int right) {
            super(top, left, bottom, right);
        }

        @Override
        public Insets getBorderInsets(Component part, Insets insets) {
            insets.set(px(top), px(left), px(bottom), px(right));
            return insets;
        }
    }

    private static final class Lines extends MatteBorder {

        private Lines(int top, int left, int bottom, int right, Color color) {
            super(top, left, bottom, right, color);
        }

        @Override
        public Insets getBorderInsets(Component part, Insets insets) {
            insets.set(thin(top), thin(left), thin(bottom), thin(right));
            return insets;
        }
    }

    private static final class Frame extends LineBorder {

        private Frame(Color color) {
            super(color);
        }

        @Override
        public Insets getBorderInsets(Component part, Insets insets) {
            thickness = thin(1);
            return super.getBorderInsets(part, insets);
        }

        @Override
        public void paintBorder(Component part, Graphics g, int x, int y, int width, int height) {
            thickness = thin(1);
            super.paintBorder(part, g, x, y, width, height);
        }
    }

    private Borders() {
    }
}
