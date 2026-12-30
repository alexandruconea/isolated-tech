package com.evefarm.ui;

import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.UiColors;
import com.formdev.flatlaf.ui.FlatSliderUI;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.JComponent;
import javax.swing.plaf.ComponentUI;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

import static com.evefarm.ui.scale.Scale.px;
import static com.evefarm.ui.scale.Scale.thin;

public final class NewEdenSliderUI extends FlatSliderUI {

    private static final int THICK = 5;
    private static final int THUMB = 5;

    public static ComponentUI createUI(JComponent slider) {
        return new NewEdenSliderUI();
    }

    @Override
    public void paintTrack(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        int thick = px(THICK);
        int thin = thin(1);
        int top = trackRect.y + (trackRect.height - thick) / 2;
        g.setColor(UiColors.themed("TextField.background", slider.getBackground()));
        g.fill(new Rectangle2D.Double(trackRect.x, top, trackRect.width, thick));
        g.setColor(getTrackColor());
        g.setStroke(Shapes.thinLine());
        g.draw(new Rectangle2D.Double(trackRect.x + thin / 2.0, top + thin / 2.0, trackRect.width - thin,
                thick - thin));
        g.setColor(getTrackValueColor());
        g.fill(new Rectangle2D.Double(trackRect.x + thin, top + thin,
                thumbRect.x + thumbRect.width / 2.0 - trackRect.x - thin, thick - 2 * thin));
        g.dispose();
    }

    @Override
    public void paintThumb(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        int wide = px(THUMB);
        int left = thumbRect.x + (thumbRect.width - wide) / 2;
        boolean lit = slider.isEnabled() && (thumbHover || thumbPressed || FlatUIUtils.isPermanentFocusOwner(slider));
        for (int far = lit ? 3 : 0; far > 0; far--) {
            g.setColor(UiColors.withAlpha(thumbColor, 40));
            g.fill(new Rectangle2D.Double(left - px(far), thumbRect.y - px(far), wide + 2 * px(far),
                    thumbRect.height + 2 * px(far)));
        }
        g.setColor(stateColor(slider, thumbHover, thumbPressed, thumbColor, disabledThumbColor, null,
                hoverThumbColor, pressedThumbColor));
        g.fill(new Rectangle2D.Double(left, thumbRect.y, wide, thumbRect.height));
        g.dispose();
    }
}
