package com.evefarm.ui;

import com.evefarm.ui.base.Icons;
import com.evefarm.util.Text;

import javax.swing.JButton;
import javax.swing.JOptionPane;
import java.awt.Component;
import java.util.List;

final class StarMapClearAll {

    enum Answer { EVERYTHING, ALL_BUT_THE_PINS, NOTHING }

    static final String TITLE = "Clear All";
    static final String CLEAR_EVERYTHING = "Clear Everything";
    static final String KEEP_PINS = "Keep My Pins";
    static final String CANCEL = "Cancel";

    static JButton button(Runnable onClick) {
        JButton button = new JButton(TITLE, Icons.CLEAR);
        button.setToolTipText("Bring the map back to its normal settings: the whole map in the colors of security, "
                + "without routes, jumps, avoided systems or pins");
        button.setFocusable(false);
        button.addActionListener(e -> onClick.run());
        return button;
    }

    static Answer ask(Component near, int pins, int avoided) {
        if (pins == 0 && avoided == 0) {
            return Answer.EVERYTHING;
        }
        List<String> options = pins == 0 ? List.of(CLEAR_EVERYTHING, CANCEL)
                : List.of(CLEAR_EVERYTHING, KEEP_PINS, CANCEL);
        int chosen = JOptionPane.showOptionDialog(near, question(pins, avoided), TITLE, JOptionPane.DEFAULT_OPTION,
                JOptionPane.QUESTION_MESSAGE, null, options.toArray(), CLEAR_EVERYTHING);
        return switch (chosen < 0 ? CANCEL : options.get(chosen)) {
            case CLEAR_EVERYTHING -> Answer.EVERYTHING;
            case KEEP_PINS -> Answer.ALL_BUT_THE_PINS;
            default -> Answer.NOTHING;
        };
    }

    private static String question(int pins, int avoided) {
        String removed = pins == 0 ? "" : "removes your " + (pins == 1 ? "pin" : Text.count(pins, "pin"));
        String free = avoided == 0 ? "" : "lets your routes go through the "
                + (avoided == 1 ? "system" : Text.count(avoided, "system")) + " you avoid now";
        return "This also " + removed + (removed.isEmpty() || free.isEmpty() ? "" : " and ") + free + ".";
    }

    private StarMapClearAll() {
    }
}
