package com.evefarm.ui.base;

import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static com.evefarm.ui.base.Parts.layOut;
import static org.junit.jupiter.api.Assertions.assertEquals;

class WrapFlowLayoutTest {

    @Test
    void whatDoesNotFitGoesToASecondLineThatIsCountedInTheHeight() {
        JPanel row = new JPanel(new WrapFlowLayout(6, 6));
        for (int i = 0; i < 3; i++) {
            JPanel part = new JPanel();
            part.setPreferredSize(new Dimension(120, 30));
            row.add(part);
        }

        assertEquals(new Dimension(384, 42), row.getPreferredSize(), "one line before it has a width");

        row.setSize(300, 100);
        row.doLayout();

        assertEquals(new Point(6, 42), row.getComponent(2).getLocation());
        assertEquals(78, row.getPreferredSize().height);
    }

    @Test
    void theSecondLineIsAskedForEveryTimeItIsNeeded() throws Exception {
        AtomicInteger asked = new AtomicInteger();
        JPanel row = threeParts(asked);

        assertEquals(1, askedWhenLaidOut(row, asked, 300, 42));
        assertEquals(0, askedWhenLaidOut(row, asked, 300, 42), "asking once is enough when there is no more room");
        assertEquals(0, askedWhenLaidOut(row, asked, 300, 78));
        row.getComponent(2).setVisible(false);
        assertEquals(0, askedWhenLaidOut(row, asked, 300, 42));
        assertEquals(1, askedWhenLaidOut(row, asked, 200, 42), "the second line is needed again");
    }

    @Test
    void whatIsAroundARowGetsTheHeightOfAllItsLinesWhateverTheWidth() throws Exception {
        AtomicInteger asked = new AtomicInteger();
        JPanel row = threeParts(asked);
        JPanel around = new JPanel(new BorderLayout());
        around.add(row, BorderLayout.NORTH);
        JPanel page = new JPanel(new BorderLayout());
        page.add(around, BorderLayout.NORTH);

        for (int width : List.of(500, 300, 200, 300, 500, 200)) {
            asked.set(0);
            page.setSize(width, 400);
            layOut(page);
            SwingUtilities.invokeAndWait(() -> { });
            if (asked.get() > 0) {
                layOut(page);
            }
            assertEquals(row.getPreferredSize().height, around.getHeight(), width + " wide");
        }
    }

    @Test
    void theSearchFieldGetsNarrowerBeforeTheLastPartGoesToASecondLine() {
        JPanel search = new JPanel();
        search.setPreferredSize(new Dimension(200, 30));
        JPanel row = new JPanel(new WrapFlowLayout(6, 6, search));
        row.add(search);
        for (int i = 0; i < 2; i++) {
            JPanel part = new JPanel();
            part.setPreferredSize(new Dimension(100, 20));
            row.add(part);
        }

        assertEquals(List.of(new Rectangle(6, 6, 200, 30), new Rectangle(212, 11, 100, 20),
                new Rectangle(318, 11, 100, 20)), placesAt(row, 424), "there is room for all of it");
        assertEquals(List.of(new Rectangle(6, 6, 150, 30), new Rectangle(162, 11, 100, 20),
                new Rectangle(268, 11, 100, 20)), placesAt(row, 374));
        assertEquals(42, row.getPreferredSize().height);
        assertEquals(new Rectangle(6, 6, 120, 30), placesAt(row, 344).getFirst(), "no narrower than this");
        assertEquals(List.of(new Rectangle(6, 6, 200, 30), new Rectangle(212, 11, 100, 20),
                new Rectangle(6, 42, 100, 20)), placesAt(row, 343));
        assertEquals(68, row.getPreferredSize().height);
    }

    private static List<Rectangle> placesAt(JPanel row, int width) {
        row.setSize(width, 100);
        row.doLayout();
        return Arrays.stream(row.getComponents()).map(Component::getBounds).toList();
    }

    private static JPanel threeParts(AtomicInteger asked) {
        JPanel row = new JPanel(new WrapFlowLayout(6, 6)) {
            @Override
            public void revalidate() {
                asked.incrementAndGet();
            }
        };
        for (int i = 0; i < 3; i++) {
            JPanel part = new JPanel();
            part.setPreferredSize(new Dimension(120, 30));
            row.add(part);
        }
        return row;
    }

    private static int askedWhenLaidOut(JPanel row, AtomicInteger asked, int width, int height) throws Exception {
        asked.set(0);
        row.setSize(width, height);
        row.doLayout();
        SwingUtilities.invokeAndWait(() -> { });
        return asked.get();
    }
}
