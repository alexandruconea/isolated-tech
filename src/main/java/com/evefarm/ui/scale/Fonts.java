package com.evefarm.ui.scale;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComponent;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import java.awt.Font;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

public final class Fonts {

    public static void follow(JComponent part, UnaryOperator<Font> made) {
        AtomicReference<Font> usual = new AtomicReference<>();
        AtomicReference<Font> own = new AtomicReference<>();
        Scale.follow(part, "font", () -> {
            if (part.getFont() != own.get()) {
                usual.set(part.getFont());
            }
            own.set(new FontUIResource(made.apply(usual.get())));
            part.setFont(own.get());
        });
    }

    public static void ofLabels(JComponent part) {
        Scale.follow(part, "font", () -> part.setFont(UIManager.getFont("Label.font")));
    }

    public static Font at100() {
        Font font = usual();
        double system = Scale.factor() / UIScale.getZoomFactor();
        return system == 1 ? font : font.deriveFont((float) (font.getSize2D() / system));
    }

    // for what keeps its size when the app is enlarged
    public static Font usual() {
        Font font = UIManager.getFont("Label.font");
        float zoom = UIScale.getZoomFactor();
        return zoom == 1 ? font : font.deriveFont((float) Math.round(font.getSize2D() / zoom));
    }

    private Fonts() {
    }
}
