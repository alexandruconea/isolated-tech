package com.evefarm.ui.scale;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.util.List;
import java.util.stream.Stream;

public final class Screens {

    public static List<Rectangle> all() {
        return Stream.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices())
                .map(GraphicsDevice::getDefaultConfiguration).map(Screens::usable).toList();
    }

    public static Rectangle of(Component part) {
        return part.getGraphicsConfiguration() == null ? null : usable(part.getGraphicsConfiguration());
    }

    private static Rectangle usable(GraphicsConfiguration screen) {
        Rectangle whole = screen.getBounds();
        Insets taken = Toolkit.getDefaultToolkit().getScreenInsets(screen);
        return new Rectangle(whole.x + taken.left, whole.y + taken.top, whole.width - taken.left - taken.right,
                whole.height - taken.top - taken.bottom);
    }

    public static void resize(Window window, Dimension wanted) {
        Rectangle screen = of(window);
        Rectangle old = window.getBounds();
        if (screen == null) {
            window.setSize(wanted);
            return;
        }
        Rectangle place = placed(old, wanted, screen);
        if (!place.equals(old)) {
            window.setBounds(place);
        }
    }

    static Rectangle placed(Rectangle old, Dimension wanted, Rectangle screen) {
        int width = Math.min(wanted.width, screen.width);
        int height = Math.min(wanted.height, screen.height);
        return new Rectangle(Math.clamp(old.x + (old.width - width) / 2, screen.x, screen.x + screen.width - width),
                Math.clamp(old.y + (old.height - height) / 2, screen.y, screen.y + screen.height - height), width,
                height);
    }

    private Screens() {
    }
}
