package com.evefarm.ui;

import com.evefarm.model.PlanetType;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PlanetScheme;
import com.evefarm.service.PlanetScheme.Item;
import com.evefarm.service.PlanetScheme.Kind;
import com.evefarm.service.PlanetScheme.Node;
import com.evefarm.service.PlanetsThere;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.UiColors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanetDiagramTest {

    private static final PlanetScheme SCHEME = new PlanetScheme(SavedPlanets.CHAINS);
    private static final Node ROBOTICS = new Item(SavedPlanets.id("Robotics"));
    private static final Node VACCINES = new Item(SavedPlanets.id("Vaccines"));
    private static final Node BASE_METALS = new Item(SavedPlanets.id("Base Metals"));
    private static final Node BARREN = new Kind(PlanetType.BARREN);

    private final List<String> shown = new ArrayList<>();
    private final List<Integer> wanted = new ArrayList<>();
    private PlanetDiagram diagram;

    @BeforeEach
    void setUp() {
        ItemIconService icons = mock(ItemIconService.class);
        when(icons.liveImage(any(), anyInt())).thenReturn(Icons.INFO);
        diagram = new PlanetDiagram(icons, new PlanetDiagram.Listener() {
            @Override
            public void shown(Node node, boolean kept) {
                shown.add((node == null ? "nothing" : diagram.name(node)) + (kept ? " kept" : ""));
            }

            @Override
            public void wanted(int typeId) {
                wanted.add(typeId);
            }
        });
    }

    private void show(PlanetsThere there) {
        diagram.show(SCHEME, SavedPlanets.CHAINS, there);
        diagram.setSize(1_400, 800);
        shown.clear();
    }

    private Rectangle place(Node node) {
        return diagram.places().nodes().get(node);
    }

    private BufferedImage picture() {
        BufferedImage picture = new BufferedImage(1_400, 800, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        diagram.paint(g);
        g.dispose();
        return picture;
    }

    private double share(Color color, BufferedImage picture, Node node) {
        Rectangle place = place(node);
        int[] pixels = picture.getRGB(place.x, place.y, place.width, place.height, null, 0, place.width);
        return (double) IntStream.of(pixels).filter(pixel -> pixel == color.getRGB()).count() / pixels.length;
    }

    @Test
    void pointingShowsAndClickingKeeps() {
        show(null);

        Mouse.move(diagram, place(ROBOTICS));
        Mouse.move(diagram, place(ROBOTICS));
        Mouse.move(diagram, place(VACCINES));
        assertEquals(List.of("Robotics", "Vaccines"), shown);

        Mouse.press(diagram, place(ROBOTICS), 1);
        Mouse.move(diagram, place(VACCINES));
        assertEquals(ROBOTICS, diagram.shown());
        assertEquals("Robotics kept", shown.getLast());

        Mouse.press(diagram, place(ROBOTICS), 1);
        Mouse.leave(diagram);
        assertNull(diagram.shown());
        assertEquals("nothing", shown.getLast());
    }

    @Test
    void escapeOrAClickBesideForgetsWhatWasKept() {
        show(null);
        diagram.keep(ROBOTICS);
        Object forget = diagram.getInputMap().get(KeyStroke.getKeyStroke("ESCAPE"));
        diagram.getActionMap().get(forget).actionPerformed(new ActionEvent(diagram, 0, ""));
        assertNull(diagram.shown());

        diagram.keep(BASE_METALS);
        Mouse.press(diagram, Mouse.at(1, 1), 1);
        assertNull(diagram.shown());
    }

    @Test
    void aDoubleClickPlansOnlyWhatIsMade() {
        show(null);
        for (Node node : List.of(ROBOTICS, BASE_METALS, BARREN)) {
            Mouse.press(diagram, place(node), 1);
            Mouse.press(diagram, place(node), 2);
        }

        assertEquals(List.of(SavedPlanets.id("Robotics")), wanted);
    }

    @Test
    void theToolTipNamesWhatIsPointedAtButNotShown() {
        show(null);
        diagram.keep(ROBOTICS);

        assertEquals("Vaccines", diagram.getToolTipText(Mouse.moving(diagram, place(VACCINES))));
        assertNull(diagram.getToolTipText(Mouse.moving(diagram, place(ROBOTICS))));
        assertNull(diagram.getToolTipText(Mouse.moving(diagram, Mouse.at(1, 1))));
    }

    @Test
    void whatThePlaceDoesntHaveIsDimmed() {
        StarMapColors colors = StarMapColors.ofTheme();
        Color box = UiColors.blend(colors.foreground(), colors.card(), 0.06);
        show(null);
        assertTrue(share(box, picture(), VACCINES) > 0.5);

        show(new PlanetsThere(Map.of(PlanetType.PLASMA, List.of("Uedama I"))));
        BufferedImage there = picture();

        assertTrue(share(box, there, VACCINES) < 0.2);
        assertTrue(share(box, there, ROBOTICS) > 0.5);
    }

    @Test
    void theChainOfWhatIsKeptIsColored() {
        show(new PlanetsThere(Map.of(PlanetType.BARREN, List.of("Uedama I"))));
        BufferedImage before = picture();
        diagram.keep(ROBOTICS);
        BufferedImage after = picture();
        StarMapColors colors = StarMapColors.ofTheme();

        Color missing = UiColors.blend(colors.hue(PlanetDiagram.RED), colors.card(), 0.22);
        Color source = UiColors.blend(colors.hue(PlanetDiagram.BLUE), colors.card(), 0.22);
        Node heavyMetals = new Item(SavedPlanets.id("Heavy Metals"));
        assertEquals(0, share(missing, before, heavyMetals));
        assertTrue(share(missing, after, heavyMetals) > 0.5);
        assertTrue(share(source, after, BASE_METALS) > 0.5);
        assertTrue(share(UiColors.blend(colors.accent(), colors.card(), 0.3), after, ROBOTICS) > 0.5);
    }

    @Test
    void nothingHappensBeforeThereIsSomethingToShow() {
        diagram.setSize(1_400, 800);

        assertEquals(new Dimension(), diagram.getPreferredSize());
        assertEquals(picture().getRGB(0, 0), picture().getRGB(700, 400));
        Mouse.move(diagram, Mouse.at(100, 100));
        Mouse.press(diagram, Mouse.at(100, 100), 1);
        assertEquals(List.of(), shown);
    }

    @Test
    void itFillsAWindowThatIsLargeEnoughAndScrollsInASmallOne() {
        show(null);
        JScrollPane scroll = new JScrollPane(diagram);
        Dimension least = diagram.getPreferredSize();

        scroll.getViewport().setSize(least.width + 200, least.height - 100);
        assertTrue(diagram.getScrollableTracksViewportWidth());
        assertFalse(diagram.getScrollableTracksViewportHeight());
        scroll.getViewport().setSize(least.width - 200, least.height + 100);
        assertFalse(diagram.getScrollableTracksViewportWidth());
        assertTrue(diagram.getScrollableTracksViewportHeight());
    }
}
