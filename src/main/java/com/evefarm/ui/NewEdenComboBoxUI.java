package com.evefarm.ui;

import com.evefarm.ui.base.Shapes;
import com.formdev.flatlaf.ui.FlatComboBoxUI;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.JComponent;
import javax.swing.plaf.ComponentUI;
import java.awt.Graphics;
import java.awt.Graphics2D;

import static com.evefarm.ui.scale.Scale.px;

public final class NewEdenComboBoxUI extends FlatComboBoxUI {

    public static ComponentUI createUI(JComponent combo) {
        return new NewEdenComboBoxUI();
    }

    @Override
    public void update(Graphics graphics, JComponent combo) {
        Graphics2D g = (Graphics2D) graphics.create();
        float edge = FlatUIUtils.getBorderFocusWidth(combo);
        g.clip(Shapes.cutBox(edge, edge, combo.getWidth() - 2 * edge, combo.getHeight() - 2 * edge,
                px(CutOutline.CORNER)));
        super.update(g, combo);
        g.dispose();
    }
}
