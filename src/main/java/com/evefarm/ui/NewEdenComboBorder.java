package com.evefarm.ui;

import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.formdev.flatlaf.ui.FlatRoundBorder;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;

import static com.evefarm.ui.scale.Scale.px;

public final class NewEdenComboBorder extends FlatRoundBorder {

    @Override
    public void paintBorder(Component combo, Graphics g, int x, int y, int width, int height) {
        Color outline = getOutlineColor(combo);
        Color line = outline != null ? outline : (Color) getBorderColor(combo);
        Color accent = Icons.accent();
        CutOutline.paint(g, x, y, width, height, px((float) getFocusWidth(combo)), line,
                combo.isEnabled() ? UiColors.blend(accent, line, 0.55) : null, isFocused(combo) ? accent : null);
    }
}
