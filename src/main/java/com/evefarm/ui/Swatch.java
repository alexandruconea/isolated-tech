package com.evefarm.ui;

import com.evefarm.ui.base.Drawing;

import java.awt.Color;
import java.awt.Graphics2D;

record Swatch(Color color, int size) implements Drawing {

    private static final int DOT = 10;

    static Swatch dot(Color color) {
        return new Swatch(color, DOT);
    }

    @Override
    public void draw(Graphics2D g) {
        g.setColor(color);
        g.fillOval(0, 0, size, size);
    }

    @Override
    public int width() {
        return size;
    }

    @Override
    public int height() {
        return size;
    }
}
