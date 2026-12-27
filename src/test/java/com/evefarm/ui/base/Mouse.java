package com.evefarm.ui.base;

import javax.swing.JComponent;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;

public final class Mouse {

    public static void click(JComponent component, Rectangle place, int clicks) {
        press(component, place, clicks);
        release(component, place, clicks);
        MouseEvent event = event(component, MouseEvent.MOUSE_CLICKED, place, clicks);
        for (MouseListener listener : component.getMouseListeners()) {
            if (isOurs(listener)) {
                listener.mouseClicked(event);
            }
        }
    }

    public static void press(JComponent component, Rectangle place, int clicks) {
        MouseEvent event = event(component, MouseEvent.MOUSE_PRESSED, place, clicks);
        for (MouseListener listener : component.getMouseListeners()) {
            if (isOurs(listener)) {
                listener.mousePressed(event);
            }
        }
    }

    public static void release(JComponent component, Rectangle place, int clicks) {
        MouseEvent event = event(component, MouseEvent.MOUSE_RELEASED, place, clicks);
        for (MouseListener listener : component.getMouseListeners()) {
            if (isOurs(listener)) {
                listener.mouseReleased(event);
            }
        }
    }

    public static MouseEvent moving(JComponent component, Rectangle place) {
        return event(component, MouseEvent.MOUSE_MOVED, place, 0);
    }

    public static void move(JComponent component, Rectangle place) {
        MouseEvent event = moving(component, place);
        for (MouseMotionListener listener : component.getMouseMotionListeners()) {
            if (isOurs(listener)) {
                listener.mouseMoved(event);
            }
        }
    }

    public static void leave(JComponent component) {
        MouseEvent event = event(component, MouseEvent.MOUSE_EXITED, new Rectangle(-10, -10, 1, 1), 0);
        for (MouseListener listener : component.getMouseListeners()) {
            if (isOurs(listener)) {
                listener.mouseExited(event);
            }
        }
    }

    public static Rectangle at(int x, int y) {
        return new Rectangle(x, y, 1, 1);
    }

    private static boolean isOurs(Object listener) {
        return listener.getClass().getName().startsWith("com.evefarm.");
    }

    private static MouseEvent event(JComponent component, int id, Rectangle place, int clicks) {
        boolean ofAButton = id <= MouseEvent.MOUSE_RELEASED;
        return new MouseEvent(component, id, 0, 0, (int) place.getCenterX(), (int) place.getCenterY(), clicks, false,
                ofAButton ? MouseEvent.BUTTON1 : MouseEvent.NOBUTTON);
    }

    private Mouse() {
    }
}
