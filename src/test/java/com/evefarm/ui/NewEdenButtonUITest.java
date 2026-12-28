package com.evefarm.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.AbstractButton;
import javax.swing.JToggleButton;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(NewEdenLook.class)
class NewEdenButtonUITest {

    private static float light(AbstractButton button) {
        return ((NewEdenButtonUI) button.getUI()).glowing();
    }

    @Test
    void aButtonIsLitWhileItIsSelected() {
        JToggleButton button = new JToggleButton("Month");
        assertEquals(0, light(button));

        button.setSelected(true);
        assertEquals(1, light(button));

        button.setSelected(false);
        assertEquals(0, light(button));
    }

    @Test
    void aButtonThatIsSelectedFromTheStartIsLitToo() {
        assertEquals(1, light(new JToggleButton("Month", true)));

        JToggleButton afterTheThemeChanges = new JToggleButton("Month");
        afterTheThemeChanges.setSelected(true);
        afterTheThemeChanges.updateUI();
        assertEquals(1, light(afterTheThemeChanges));
    }
}
