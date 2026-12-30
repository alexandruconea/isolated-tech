package com.evefarm.ui.scale;

import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.border.Border;
import javax.swing.border.LineBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.stream.Stream;

import static com.evefarm.ui.scale.ScaledLook.scale;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(ScaledLook.class)
class LayoutsTest {

    private static JComponent part() {
        JPanel part = new JPanel();
        part.setPreferredSize(new Dimension(20, 10));
        part.setMinimumSize(new Dimension(20, 10));
        return part;
    }

    private static JPanel holding(LayoutManager layout, Object... places) {
        JPanel panel = new JPanel(layout);
        Stream.of(places).forEach(place -> panel.add(part(), place));
        return panel;
    }

    private static List<Dimension> sizes(JPanel... panels) {
        return Stream.of(panels).map(panel -> {
            panel.invalidate();
            assertEquals(panel.getMinimumSize(), panel.getPreferredSize());
            panel.setSize(panel.getPreferredSize());
            Parts.layOut(panel);
            return panel.getPreferredSize();
        }).toList();
    }

    @Test
    void theGapsOfEveryLayoutGrow() {
        JPanel edges = holding(Layouts.border(6, 4), BorderLayout.WEST, BorderLayout.CENTER, BorderLayout.SOUTH);
        JPanel flow = holding(Layouts.flow(FlowLayout.LEFT, 6, 4), "1", "2");
        JPanel grid = holding(Layouts.grid(2, 2, 6, 4), "1", "2", "3", "4");
        assertEquals(List.of(new Dimension(46, 24), new Dimension(58, 18), new Dimension(46, 24)),
                sizes(edges, flow, grid));

        scale(200);
        assertEquals(List.of(new Dimension(52, 28), new Dimension(76, 26), new Dimension(52, 28)),
                sizes(edges, flow, grid));
        assertEquals(32, edges.getComponent(1).getX());
        assertEquals(44, flow.getComponent(1).getX());
        assertEquals(18, grid.getComponent(3).getY());

        scale(100);
        assertEquals(List.of(new Dimension(46, 24), new Dimension(58, 18), new Dimension(46, 24)),
                sizes(edges, flow, grid));
    }

    @Test
    void theRoomAroundEachPartOfAFormGrows() {
        JPanel form = new JPanel(Layouts.gridBag());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 0, 3, 8);
        form.add(part(), c);
        c.insets = new Insets(0, 0, 0, 0);
        form.add(part(), c);
        assertEquals(List.of(new Dimension(48, 16)), sizes(form));

        scale(200);
        assertEquals(List.of(new Dimension(56, 22)), sizes(form));
        GridBagLayout layout = (GridBagLayout) form.getLayout();
        layout.setConstraints(form.getComponent(0), layout.getConstraints(form.getComponent(0)));
        assertEquals(List.of(new Dimension(56, 22)), sizes(form));
        scale(150);
        assertEquals(List.of(new Dimension(52, 20)), sizes(form));
        scale(100);
        assertEquals(List.of(new Dimension(48, 16)), sizes(form));
    }

    @Test
    void emptyRoomGrowsInOneDirectionOnly() {
        JPanel part = new JPanel();
        part.setPreferredSize(new Dimension(20, 34));
        assertEquals(List.of(new Dimension(8, 0), new Dimension(0, 12), new Dimension(0, 34)),
                Stream.of(Gaps.across(8), Gaps.down(12), Gaps.asHighAs(part)).map(JComponent::getPreferredSize)
                        .toList());

        scale(200);
        assertEquals(new Dimension(16, 0), Gaps.across(8).getMinimumSize());
        assertEquals(new Dimension(16, Short.MAX_VALUE), Gaps.across(8).getMaximumSize());
        assertEquals(new Dimension(Short.MAX_VALUE, 24), Gaps.down(12).getMaximumSize());
    }

    @Test
    void theRoomInABorderGrowsAndItsLinesStayThin() {
        JPanel part = new JPanel();
        Border room = Borders.empty(1, 2, 3, 4);
        Border line = Borders.lines(0, 0, 1, 0, Color.RED);
        assertEquals(new Insets(1, 2, 3, 4), room.getBorderInsets(part));
        assertEquals(new Insets(1, 1, 1, 1), Borders.frame(Color.RED).getBorderInsets(part));

        scale(150);
        assertEquals(new Insets(2, 3, 5, 6), room.getBorderInsets(part));
        assertEquals(new Insets(0, 0, 1, 0), line.getBorderInsets(part));
        scale(200);
        assertEquals(new Insets(0, 0, 2, 0), line.getBorderInsets(part));
    }

    private static int[] drawn(Border border, double byTheDisplay) {
        BufferedImage picture = new BufferedImage(80, 60, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        g.scale(byTheDisplay, byTheDisplay);
        border.paintBorder(new JPanel(), g, 0, 0, 40, 30);
        return picture.getRGB(0, 0, 80, 60, null, 0, 80);
    }

    @Test
    void aFrameIsDrawnLikeTheUsualLineAroundAPart() {
        Border frame = Borders.frame(Color.RED);
        for (double byTheDisplay : new double[] {1, 1.25, 1.5, 1.75}) {
            assertArrayEquals(drawn(new LineBorder(Color.RED), byTheDisplay), drawn(frame, byTheDisplay));
        }

        scale(200);
        assertArrayEquals(drawn(new LineBorder(Color.RED, 2), 1), drawn(frame, 1));
        assertEquals(new Insets(2, 2, 2, 2), Borders.frame(Color.RED).getBorderInsets(new JPanel()));
    }
}
