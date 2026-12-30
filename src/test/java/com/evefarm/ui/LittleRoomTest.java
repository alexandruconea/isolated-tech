package com.evefarm.ui;

import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JPanel;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;

import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(ScaledLook.class)
class LittleRoomTest {

    private final List<Boolean> compact = new ArrayList<>();
    private JPanel page;

    @BeforeEach
    void setUp() {
        page = Scale.drawnElsewhere(new JPanel());
        LittleRoom.tell(page, compact::add);
    }

    private void size(int width, int height) {
        runInTheWindow(() -> page.setSize(width, height));
        runInTheWindow(() -> {
        });
    }

    @Test
    void aPageHasLittleRoomWhenItIsLowOrNarrow() {
        size(640, 640);
        size(639, 900);
        size(900, 639);

        assertEquals(List.of(false, true, true), compact);
    }

    @Test
    void thePageOfALargerAppNeedsMoreRoom() {
        for (Dimension room : List.of(new Dimension(900, 1200), new Dimension(1200, 900))) {
            size(room.width, room.height);
            assertEquals(false, compact.getLast());
            ScaledLook.scale(150);
            assertEquals(true, compact.getLast());
            ScaledLook.scale(100);
            assertEquals(false, compact.getLast());
        }
    }
}
