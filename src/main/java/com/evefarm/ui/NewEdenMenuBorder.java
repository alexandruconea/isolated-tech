package com.evefarm.ui;

import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.UiColors;
import com.formdev.flatlaf.ui.FlatPopupMenuBorder;
import com.formdev.flatlaf.ui.FlatUIUtils;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;

import static com.evefarm.ui.scale.Scale.px;

public final class NewEdenMenuBorder extends FlatPopupMenuBorder {

    private static final int CORNER = 8;

    @Override
    public void paintBorder(Component menu, Graphics graphics, int x, int y, int width, int height) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        int corner = px(CORNER);
        Path2D beyond = new Path2D.Double();
        beyond.moveTo(x + width, y + height - corner);
        beyond.lineTo(x + width, y + height);
        beyond.lineTo(x + width - corner, y + height);
        beyond.closePath();
        g.setColor(UiColors.themed("Panel.background", Color.BLACK));
        g.fill(beyond);
        g.setColor(getLineColor());
        g.setStroke(Shapes.thinLine());
        g.draw(Shapes.edge(x, y, width, height, CORNER));
        g.dispose();
    }
}
