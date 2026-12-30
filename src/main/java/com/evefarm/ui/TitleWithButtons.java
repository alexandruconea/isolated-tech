package com.evefarm.ui;

import com.evefarm.ui.scale.Layouts;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;

import static com.evefarm.ui.scale.Scale.px;

// the buttons stand at the end of the title, or below it where there is no room for both
final class TitleWithButtons extends JPanel {

    private static final int GAP = 8;

    private final JComponent buttons;
    private final int leastTitle;
    private boolean isBeside = true;

    TitleWithButtons(JComponent title, JComponent buttons, int leastTitle) {
        super(Layouts.border(GAP, 0));
        this.buttons = buttons;
        this.leastTitle = leastTitle;
        add(title, BorderLayout.CENTER);
        add(buttons, BorderLayout.EAST);
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        super.setBounds(x, y, width, height);
        boolean hasRoom = width >= px(leastTitle) + px(GAP) + widthOfTheButtons();
        if (width > 0 && hasRoom != isBeside) {
            isBeside = hasRoom;
            SwingUtilities.invokeLater(this::place);
        }
    }

    private int widthOfTheButtons() {
        return buttons.getMinimumSize().width;
    }

    private void place() {
        add(buttons, isBeside ? BorderLayout.EAST : BorderLayout.SOUTH);
        revalidate();
        repaint();
    }
}
