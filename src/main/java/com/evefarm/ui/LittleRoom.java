package com.evefarm.ui;

import com.evefarm.ui.scale.Scale;

import javax.swing.JComponent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.function.Consumer;

import static com.evefarm.ui.scale.Scale.px;

// says when a page has too little room for its large figures
final class LittleRoom {

    private static final int ENOUGH = 640;

    static void tell(JComponent page, Consumer<Boolean> compact) {
        Runnable measured = () -> compact.accept(page.getWidth() < px(ENOUGH) || page.getHeight() < px(ENOUGH));
        page.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                measured.run();
            }
        });
        Scale.onChange(page, "room", grown -> measured.run());
    }

    private LittleRoom() {
    }
}
