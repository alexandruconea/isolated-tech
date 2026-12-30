package com.evefarm.ui;

import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.UiColors;
import com.formdev.flatlaf.ui.FlatUIUtils;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.geom.Line2D;

import static com.evefarm.ui.scale.Scale.px;
import static com.evefarm.ui.scale.Scale.thin;

final class CutOutline {

    static final int CORNER = 8;

    private static final int HALO = 70;

    static void paint(Graphics graphics, int x, int y, int width, int height, float edge, Paint line, Color corner,
                      Color halo) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        int thin = thin(1);
        int cut = px(CORNER);
        double left = x + edge + thin / 2.0;
        double top = y + edge + thin / 2.0;
        double wide = width - 2 * edge - thin;
        double tall = height - 2 * edge - thin;
        if (halo != null) {
            g.setStroke(new BasicStroke(px(3f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            g.setColor(UiColors.withAlpha(halo, HALO));
            g.draw(Shapes.cutBox(left, top, wide, tall, cut));
        }
        g.setStroke(Shapes.thinLine());
        g.setPaint(line);
        g.draw(Shapes.cutBox(left, top, wide, tall, cut));
        if (corner != null) {
            g.setColor(corner);
            g.draw(new Line2D.Double(left + wide, top + tall - cut, left + wide - cut, top + tall));
        }
        g.dispose();
    }

    private CutOutline() {
    }
}
