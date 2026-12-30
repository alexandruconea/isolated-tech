package com.evefarm.ui.scale;

import com.formdev.flatlaf.FlatDarkLaf;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import java.awt.Dimension;
import java.awt.Font;

import static com.evefarm.ui.scale.Scale.px;
import static com.evefarm.ui.scale.ScaledLook.scale;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ScaledLook.class)
class SizesTest {

    @Test
    void whatIsFixedIsFixedAtEveryScale() {
        JPanel part = new JPanel();
        Sizes.fix(part, 40, 20);

        scale(150);
        assertEquals(new Dimension(60, 30), part.getPreferredSize());
        assertEquals(new Dimension(60, 30), part.getMinimumSize());
        assertEquals(new Dimension(60, 30), part.getMaximumSize());
    }

    @Test
    void aPartWithAWidthIsAsHighAsItsTextNeeds() {
        JLabel wide = Scale.drawnElsewhere(new JLabel("Text"));
        JLabel usual = Scale.drawnElsewhere(new JLabel("Text"));
        Sizes.preferWidth(wide, 200);
        Sizes.leastWidth(wide, 100);
        assertEquals(new Dimension(200, usual.getPreferredSize().height), wide.getPreferredSize());

        scale(200);
        assertEquals(new Dimension(400, usual.getPreferredSize().height), wide.getPreferredSize());
        assertEquals(new Dimension(200, usual.getPreferredSize().height), wide.getMinimumSize());
    }

    private static JTextArea longText() {
        JTextArea area = new JTextArea("How a long text is shown when there is only little room for all its words");
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    private static Dimension wrapped(int width) {
        JTextArea area = longText();
        area.setSize(width, 1000);
        return new Dimension(width, area.getPreferredSize().height);
    }

    @Test
    void aTextThatWrapsAsksForTheHeightOfItsLines() {
        JTextArea area = longText();
        Sizes.wrap(area, () -> px(150));
        assertEquals(wrapped(150), area.getPreferredSize());
        assertTrue(area.getPreferredSize().height >= 3 * area.getFontMetrics(area.getFont()).getHeight());

        scale(200);
        assertEquals(wrapped(300), area.getPreferredSize());
    }

    @Test
    void theRowsOfATableAndTheStepOfTheWheelGrow() {
        JTable table = new JTable(3, 2);
        JScrollPane pane = new JScrollPane(table);
        Sizes.rows(table, 24);
        Sizes.step(pane, 16);

        scale(125);
        assertEquals(30, table.getRowHeight());
        assertEquals(20, pane.getVerticalScrollBar().getUnitIncrement());
    }

    @Test
    void aFontMadeFromTheUsualOneIsNotMadeTwice() {
        JLabel title = new JLabel("Title");
        Fonts.follow(title, font -> font.deriveFont(Font.BOLD, font.getSize2D() * 2));
        float usual = Fonts.usual().getSize2D();
        assertEquals(2 * usual, title.getFont().getSize2D());

        scale(200);
        assertEquals(4 * usual, title.getFont().getSize2D(), 2);
        assertTrue(title.getFont().isBold());
        scale(100);
        assertEquals(2 * usual, title.getFont().getSize2D());
    }

    @Test
    void theFontForWhatKeepsItsSizeDoesNotGrow() {
        Font usual = Fonts.usual();
        JLabel label = new JLabel();
        Fonts.ofLabels(label);

        scale(150);
        assertEquals(usual.getSize2D(), Fonts.usual().getSize2D());
        assertEquals(usual.getSize2D(), Fonts.at100().getSize2D(), 1);
        assertTrue(label.getFont().getSize2D() > usual.getSize2D());
    }

    @Test
    void theLettersOfADrawingAreNotEnlargedTwiceWhenTheDesktopAlreadyDoesIt() {
        System.setProperty("flatlaf.uiScale", "1.25");
        try {
            runInTheWindow(FlatDarkLaf::setup);
            assertEquals(1.25, Scale.factor());
            assertEquals(Fonts.usual().getSize2D() / 1.25, Fonts.at100().getSize2D(), 1e-4);
        } finally {
            System.clearProperty("flatlaf.uiScale");
            runInTheWindow(FlatDarkLaf::setup);
        }
    }
}
