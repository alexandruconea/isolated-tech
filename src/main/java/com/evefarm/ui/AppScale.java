package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.scale.Renewal;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.Screens;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.util.UIScale;

import javax.swing.UIManager;
import java.awt.AWTEvent;
import java.awt.Dialog;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowEvent;
import java.util.List;

public final class AppScale {

    public static final int USUAL = 100;
    static final int LEAST_WIDTH = 1000;
    static final int LEAST_HEIGHT = 650;
    private static final List<Integer> SCALES = List.of(USUAL, 110, 125, 150, 175, 200);

    private final SettingsDao settings;

    AppScale(SettingsDao settings) {
        this.settings = settings;
    }

    // after the look is chosen and before the first window is made
    public static void start(SettingsDao settings) {
        if (isPossible()) {
            int wanted = settings.getInt(SettingsDao.APP_SCALE, USUAL);
            UIScale.setZoomFactor(largestUpTo(wanted, choices()) / 100f);
        }
    }

    static boolean isPossible() {
        return UIManager.getLookAndFeel() instanceof FlatLaf;
    }

    static List<Integer> choices() {
        return choices(Screens.all(), Scale.factor() / UIScale.getZoomFactor());
    }

    static List<Integer> choices(List<Rectangle> screens, double withoutScale) {
        return SCALES.stream().filter(percent -> percent == USUAL || screens.stream().anyMatch(screen ->
                LEAST_WIDTH * withoutScale * percent / 100 <= screen.width
                        && LEAST_HEIGHT * withoutScale * percent / 100 <= screen.height)).toList();
    }

    static int largestUpTo(int wanted, List<Integer> choices) {
        return choices.stream().filter(percent -> percent <= wanted).reduce(USUAL, Math::max);
    }

    static int current() {
        return Math.round(UIScale.getZoomFactor() * 100);
    }

    void choose(int percent) {
        settings.set(SettingsDao.APP_SCALE, String.valueOf(percent));
        Renewal.to(percent / 100f);
    }

    void listen() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventPostProcessor(this::pressed);
        Toolkit.getDefaultToolkit().addAWTEventListener(AppScale::happened, AWTEvent.WINDOW_EVENT_MASK);
    }

    static void happened(AWTEvent event) {
        if (event.getID() == WindowEvent.WINDOW_OPENED && event.getSource() instanceof Dialog dialog) {
            Screens.resize(dialog, dialog.getSize());
        }
    }

    boolean pressed(KeyEvent e) {
        int held = e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK
                | InputEvent.ALT_GRAPH_DOWN_MASK | InputEvent.META_DOWN_MASK);
        if (e.isConsumed() || e.getID() != KeyEvent.KEY_PRESSED || held != InputEvent.CTRL_DOWN_MASK
                || !isPossible()) {
            return false;
        }
        List<Integer> choices = choices();
        int now = current();
        int wanted = switch (e.getKeyCode()) {
            case KeyEvent.VK_PLUS, KeyEvent.VK_EQUALS, KeyEvent.VK_ADD ->
                    choices.stream().filter(percent -> percent > now).findFirst().orElse(now);
            case KeyEvent.VK_MINUS, KeyEvent.VK_SUBTRACT -> largestUpTo(now - 1, choices);
            case KeyEvent.VK_0, KeyEvent.VK_NUMPAD0 -> USUAL;
            default -> 0;
        };
        if (wanted == 0) {
            return false;
        }
        if (wanted != now) {
            choose(wanted);
        }
        return true;
    }
}
