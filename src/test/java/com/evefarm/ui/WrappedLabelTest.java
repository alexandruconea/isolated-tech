package com.evefarm.ui;

import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JLabel;

import static com.evefarm.ui.scale.ScaledLook.scale;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ScaledLook.class)
class WrappedLabelTest {

    @Test
    void theTextWrapsAtTheSameWordsWhenItGrows() {
        JLabel label = WrappedLabel.of("Close <EVE> before you go on, or it writes its own settings back over these",
                150, null);
        int width = label.getPreferredSize().width;
        int lines = label.getPreferredSize().height / label.getFontMetrics(label.getFont()).getHeight();
        assertTrue(lines > 1, () -> "in " + lines + " line");
        assertTrue(label.getText().contains("&lt;EVE&gt;"), label.getText());

        scale(200);
        assertEquals(2.0 * width, label.getPreferredSize().width, 4);
        assertEquals(lines, label.getPreferredSize().height / label.getFontMetrics(label.getFont()).getHeight());
    }
}
