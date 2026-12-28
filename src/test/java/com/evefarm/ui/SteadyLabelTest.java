package com.evefarm.ui;

import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import java.awt.Font;

import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SteadyLabelTest {

    private static final String WIDEST = "In 14d 0h (0000-00-00 00:00)";

    private static int widthOf(String text, Font font) {
        JLabel label = new JLabel(text);
        label.setFont(font);
        return label.getPreferredSize().width;
    }

    @Test
    void itHasRoomForItsWidestTextInTheLettersItIsShownIn() {
        runInTheWindow(() -> {
            JLabel label = new SteadyLabel(WIDEST);
            label.setText("Now");
            assertEquals(widthOf(WIDEST, label.getFont()), label.getPreferredSize().width);

            Font larger = label.getFont().deriveFont(label.getFont().getSize2D() * 1.5f);
            label.setFont(larger);
            assertEquals(widthOf(WIDEST, larger), label.getPreferredSize().width);

            String wider = WIDEST + ", and then some";
            label.setText(wider);
            assertEquals(widthOf(wider, larger), label.getPreferredSize().width);
        });
    }
}
