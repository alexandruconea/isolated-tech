package com.evefarm.ui.scale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JPanel;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static com.evefarm.ui.scale.Scale.px;
import static com.evefarm.ui.scale.Scale.thin;
import static com.evefarm.ui.scale.ScaledLook.scale;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith(ScaledLook.class)
class ScaleTest {

    @Test
    void everySizeGrowsAndIsTheSameAgainAt100() {
        assertEquals(10, px(10));
        assertEquals(1, Scale.factor());

        scale(150);
        assertEquals(15, px(10));
        assertEquals(1.5, px(1.0), 1e-6);
        assertEquals(1.5f, px(1f));
        assertEquals(new Dimension(30, 45), Scale.size(20, 30));
        assertEquals(10, Scale.at100(15));
        assertEquals(10, Scale.at100(15.0), 1e-6);

        scale(100);
        assertEquals(10, px(10));
    }

    @Test
    void linesGrowOnlyByWholePixels() {
        scale(175);
        assertEquals(List.of(0, 1, 3), List.of(thin(0), thin(1), thin(2)));
        scale(200);
        assertEquals(List.of(0, 2, 4), List.of(thin(0), thin(1), thin(2)));
    }

    @Test
    void whatTheUserDragsIsKeptAsItIsAt100() {
        scale(200);
        assertEquals(150, Scale.kept(300));
        scale(125);
        assertEquals(188, Scale.shown(150));
    }

    @Test
    void aSizeIsSetAgainAtEveryScaleAndTheLastRuleForItCounts() {
        JPanel part = new JPanel();
        Sizes.prefer(part, 300, 100);
        Sizes.prefer(part, 200, 50);
        assertEquals(new Dimension(200, 50), part.getPreferredSize());

        scale(150);
        assertEquals(new Dimension(300, 75), part.getPreferredSize());
    }

    @Test
    void thePartsMadeFirstAreToldFirst() {
        List<Integer> told = new ArrayList<>();
        List<JPanel> parts = IntStream.range(0, 30).mapToObj(number -> {
            JPanel part = Scale.drawnElsewhere(new JPanel());
            Scale.onChange(part, "size", grown -> told.add(number));
            return part;
        }).toList();

        scale(200);
        assertEquals(IntStream.range(0, parts.size()).boxed().toList(), told.subList(0, parts.size()));
    }

    @Test
    void aPartIsToldHowMuchLargerEverythingBecame() {
        List<Double> told = new ArrayList<>();
        JPanel part = Scale.drawnElsewhere(new JPanel());
        Scale.onChange(part, "size", told::add);
        assertEquals(List.of(), told);

        scale(200);
        assertEquals(2, told.getFirst(), 1e-6);
        assertEquals(List.of(1.0), told.subList(1, told.size()));

        told.clear();
        scale(200);
        assertEquals(List.of(), told, "nothing changed");
        assertSame(part, Scale.drawnElsewhere(part));
    }
}
