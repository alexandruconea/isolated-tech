package com.evefarm.ui;

import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.UiColors;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.border.EmptyBorder;
import java.awt.Color;
import java.awt.Component;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Shape;
import java.awt.geom.Line2D;

import static com.evefarm.ui.scale.Scale.px;
import static com.evefarm.ui.scale.Scale.thin;

final class NewEdenCardBorder extends EmptyBorder {

    private static final int CORNER = 14;
    private static final int GLASS = 9;
    private static final int LIT = 170;

    NewEdenCardBorder(Insets insets) {
        super(insets);
    }

    @Override
    public Insets getBorderInsets(Component card, Insets insets) {
        insets.set(px(top), px(left), px(bottom), px(right));
        return insets;
    }

    @Override
    public void paintBorder(Component card, Graphics graphics, int x, int y, int width, int height) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        Shape box = Shapes.edge(x, y, width, height, CORNER);
        g.setStroke(Shapes.thinLine());
        Color accent = Icons.accent();
        g.setColor(UiColors.withAlpha(Color.WHITE, GLASS));
        g.fill(box);
        g.setColor(UiColors.themed("Component.borderColor", Color.DARK_GRAY));
        g.draw(box);
        g.setPaint(new GradientPaint(x, 0, UiColors.withAlpha(accent, LIT), x + Math.max(1, width * 0.7f), 0,
                UiColors.withAlpha(accent, 0)));
        g.fillRect(x, y, width, thin(1));
        g.setColor(UiColors.withAlpha(accent, LIT));
        double right = x + width - thin(1) / 2.0;
        double bottom = y + height - thin(1) / 2.0;
        g.draw(new Line2D.Double(right, bottom - px(CORNER), right - px(CORNER), bottom));
        g.dispose();
    }
}
