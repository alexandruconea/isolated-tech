package com.evefarm.ui;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Place;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PlanetTemplateEdit;
import com.evefarm.service.PlanetTemplateLinks;
import com.evefarm.service.PlanetTemplateWork;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.evefarm.model.PlanetBuilding.BASIC_FACTORY;
import static com.evefarm.model.PlanetBuilding.EXTRACTOR;
import static com.evefarm.model.PlanetBuilding.LAUNCHPAD;
import static com.evefarm.model.PlanetBuilding.STORAGE;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanetTemplateCanvasTest {

    private static final int WIDTH = 600;
    private static final int HEIGHT = 400;
    private static final int LEFT = InputEvent.BUTTON1_DOWN_MASK;
    private static final int RIGHT = InputEvent.BUTTON3_DOWN_MASK;

    private final List<String> heard = new ArrayList<>();
    private final PlanetTemplateEdit edit = new PlanetTemplateEdit(SavedPlanets.CHAINS);
    private final ItemIconService icons = mock(ItemIconService.class);
    private PlanetTemplate template;
    private Place wanted;
    private PlanetTemplateCanvas canvas;

    @BeforeEach
    void setUp() {
        when(icons.liveImage(any(), anyInt())).thenReturn(mock(Icon.class));
        template = edit.empty("Mine", 5, PlanetType.BARREN);
        for (PlanetBuilding kind : List.of(STORAGE, EXTRACTOR, BASIC_FACTORY)) {
            template = edit.add(template, kind, PlanetType.BARREN, null);
        }
        canvas = inTheWindow(() -> {
            PlanetTemplateCanvas made = new PlanetTemplateCanvas(icons, SavedPlanets.CHAINS, edit,
                    new PlanetTemplateCanvas.Listener() {
                        @Override
                        public void placed(PlanetBuilding kind, Place place) {
                            heard.add("placed " + kind);
                            wanted = place;
                        }

                        @Override
                        public void moved(int building, Place place) {
                            heard.add("moved " + building);
                            wanted = place;
                        }

                        @Override
                        public void removed(Set<Integer> buildings) {
                            heard.add("removed " + buildings.stream().sorted().toList());
                        }

                        @Override
                        public void chosen(Set<Integer> buildings) {
                            heard.add("chosen " + buildings.stream().sorted().toList());
                        }
                    });
            made.setSize(WIDTH, HEIGHT);
            show(made, template, Set.of());
            return made;
        });
    }

    private void show(PlanetTemplateCanvas on, PlanetTemplate shown, Set<Integer> chosen) {
        PlanetTemplateWork work = edit.work(shown);
        on.show(work, new PlanetTemplateLinks(work, 5_000, 0), chosen);
    }

    private Point middle(int building) {
        return inTheWindow(() -> canvas.middleOf(building));
    }

    private static void isAt(Point expected, Point point) {
        assertTrue(expected.distance(point) < 2, () -> point + " instead of " + expected);
    }

    private static Point by(Point point, int dx, int dy) {
        return new Point(point.x + dx, point.y + dy);
    }

    private void send(Component to, int id, Point at, int modifiers, int clicks) {
        boolean isDragged = id == MouseEvent.MOUSE_DRAGGED;
        int button = (modifiers & RIGHT) != 0 ? MouseEvent.BUTTON3 : MouseEvent.BUTTON1;
        runInTheWindow(() -> to.dispatchEvent(new MouseEvent(to, id, 0, modifiers, at.x, at.y, clicks, false,
                isDragged ? MouseEvent.NOBUTTON : button)));
    }

    private void click(Point at, int modifiers) {
        send(canvas, MouseEvent.MOUSE_PRESSED, at, LEFT | modifiers, 1);
        send(canvas, MouseEvent.MOUSE_RELEASED, at, modifiers, 1);
    }

    private void drag(Point from, Point to, int button) {
        send(canvas, MouseEvent.MOUSE_PRESSED, from, button, 1);
        send(canvas, MouseEvent.MOUSE_DRAGGED, to, button, 1);
        send(canvas, MouseEvent.MOUSE_RELEASED, to, button == RIGHT ? RIGHT : 0, 1);
    }

    private void press(String key) {
        runInTheWindow(() -> {
            Action action = canvas.getActionMap().get(canvas.getInputMap(JComponent.WHEN_FOCUSED)
                    .get(KeyStroke.getKeyStroke(key)));
            if (action.isEnabled()) {
                action.actionPerformed(null);
            }
        });
    }

    private BufferedImage picture() {
        return inTheWindow(() -> {
            BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            canvas.paint(g);
            g.dispose();
            return image;
        });
    }

    @Test
    void aClickChoosesABuildingAndAClickBesideItNone() {
        click(middle(2), 0);
        click(middle(3), 0);
        click(new Point(5, 5), 0);
        click(new Point(5, 5), 0);

        assertEquals(List.of("chosen [2]", "chosen [3]", "chosen []"), heard);
    }

    @Test
    void withCtrlMoreAreChosen() {
        click(middle(2), 0);
        click(middle(3), InputEvent.CTRL_DOWN_MASK);
        click(middle(2), InputEvent.SHIFT_DOWN_MASK);
        click(new Point(5, 5), InputEvent.CTRL_DOWN_MASK);
        click(middle(1), InputEvent.CTRL_DOWN_MASK);
        click(middle(1), 0);

        assertEquals(List.of("chosen [2]", "chosen [2, 3]", "chosen [3]", "chosen [1, 3]", "chosen [1]"), heard);
    }

    @Test
    void aFrameChoosesWhatIsInIt() {
        drag(new Point(1, 1), new Point(WIDTH - 1, HEIGHT - 1), LEFT);
        assertEquals(List.of("chosen [0, 1, 2, 3]"), heard);

        press("DELETE");
        press("ESCAPE");
        press("BACK_SPACE");
        press("ESCAPE");
        press("ctrl A");
        assertEquals(List.of("chosen [0, 1, 2, 3]", "removed [0, 1, 2, 3]", "chosen []", "chosen [0, 1, 2, 3]"),
                heard);
        assertEquals(Set.of(0, 1, 2, 3), canvas.chosen());
    }

    @Test
    void aBuildingIsDraggedToItsPlace() {
        Point from = middle(1);
        drag(by(from, 5, 5), by(from, 105, -55), LEFT);

        assertEquals(List.of("chosen [1]", "moved 1"), heard);
        PlanetTemplate moved = edit.move(template, 1, wanted);
        runInTheWindow(() -> show(canvas, moved, Set.of(1)));
        assertTrue(middle(1).distance(by(from, 100, -60)) < 45, () -> middle(1) + " from " + from);

        heard.clear();
        drag(from, by(from, 2, 1), LEFT);
        assertFalse(heard.contains("moved 1"), "a hand that shakes moves nothing");
    }

    @Test
    void theOtherButtonMovesTheViewAndTheWheelZooms() {
        Point first = middle(0);
        Point second = middle(1);
        drag(new Point(50, 50), new Point(80, 40), RIGHT);
        isAt(by(first, 30, -10), middle(0));
        assertEquals(List.of(), heard);

        runInTheWindow(() -> canvas.dispatchEvent(new MouseWheelEvent(canvas, MouseEvent.MOUSE_WHEEL, 0, 0,
                first.x + 30, first.y - 10, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -2)));
        isAt(by(first, 30, -10), middle(0));
        assertTrue(middle(1).distance(middle(0)) > first.distance(second));
        Point zoomed = middle(1);
        runInTheWindow(() -> show(canvas, template, Set.of()));
        assertEquals(zoomed, middle(1), "a change keeps the view");

        send(canvas, MouseEvent.MOUSE_PRESSED, new Point(3, 3), LEFT, 2);
        send(canvas, MouseEvent.MOUSE_RELEASED, new Point(3, 3), 0, 2);
        isAt(first, middle(0));
    }

    @Test
    void whatIsOutOfSightIsBroughtBack() {
        drag(new Point(50, 50), new Point(1_500, 50), RIGHT);
        assertTrue(middle(0).x > WIDTH);
        runInTheWindow(() -> canvas.reveal(0));
        assertTrue(middle(0).x < WIDTH);

        PlanetTemplate wide = edit.add(template, LAUNCHPAD, PlanetType.BARREN, new Place(1.57, 1.9));
        runInTheWindow(() -> show(canvas, wide, Set.of()));
        assertTrue(middle(4).x < WIDTH, () -> middle(4).toString());
        runInTheWindow(() -> canvas.setSize(WIDTH / 2, HEIGHT));
        assertTrue(middle(4).x < WIDTH / 2, () -> middle(4).toString());
    }

    @Test
    void theChosenAndTheIdleOnesLookDifferent() {
        BufferedImage plain = picture();
        Point extractor = middle(2);
        Point pointed = middle(1);
        assertNotEquals(0, plain.getRGB(extractor.x, extractor.y));
        assertEquals(0, plain.getRGB(3, 3));

        click(extractor, 0);
        BufferedImage chosen = picture();
        assertNotEquals(plain.getRGB(extractor.x - 25, extractor.y), chosen.getRGB(extractor.x - 25, extractor.y));

        runInTheWindow(() -> {
            assertNull(canvas.getToolTipText(Mouse.moving(canvas, Mouse.at(3, 3))));
            String says = canvas.getToolTipText(Mouse.moving(canvas, Mouse.at(extractor.x, extractor.y)));
            assertEquals("Barren Extractor Control Unit", says);
            Mouse.move(canvas, Mouse.at(pointed.x, pointed.y));
        });
        assertFalse(same(chosen, picture()));
        runInTheWindow(() -> Mouse.leave(canvas));
        assertTrue(same(chosen, picture()));

        PlanetTemplate working = edit.make(template, Set.of(2), SavedPlanets.id("Aqueous Liquids"));
        runInTheWindow(() -> show(canvas, working, Set.of(2)));
        assertFalse(same(chosen, picture()), "it says no more that it has nothing to do");
    }

    private static boolean same(BufferedImage one, BufferedImage other) {
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                if (one.getRGB(x, y) != other.getRGB(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void aNewBuildingIsDraggedInFromThePalette() {
        List<PlanetBuilding> clicked = new ArrayList<>();
        JPanel both = inTheWindow(() -> {
            PlanetTemplatePalette palette = new PlanetTemplatePalette(icons, edit, canvas, clicked::add);
            palette.show(PlanetType.BARREN);
            JPanel parent = new JPanel(null);
            parent.add(palette);
            parent.add(canvas);
            palette.setBounds(0, 0, 150, HEIGHT);
            canvas.setLocation(200, 0);
            Parts.layOut(parent);
            return parent;
        });
        AbstractButton storage = Parts.button(both, "Storage");
        int top = storage.getY();
        BufferedImage before = picture();

        send(storage, MouseEvent.MOUSE_PRESSED, new Point(5, 5), LEFT, 1);
        send(storage, MouseEvent.MOUSE_EXITED, new Point(-1, 5), LEFT, 0);
        send(storage, MouseEvent.MOUSE_DRAGGED, new Point(300, 60 - top), LEFT, 1);
        BufferedImage held = picture();
        assertFalse(same(before, held));
        send(storage, MouseEvent.MOUSE_DRAGGED, new Point(170, 60 - top), LEFT, 1);
        assertTrue(same(before, picture()), "nothing is shown beside the surface");
        send(storage, MouseEvent.MOUSE_RELEASED, new Point(170, 60 - top), 0, 1);
        assertEquals(List.of(), heard);

        send(storage, MouseEvent.MOUSE_PRESSED, new Point(5, 5), LEFT, 1);
        send(storage, MouseEvent.MOUSE_EXITED, new Point(-1, 5), LEFT, 0);
        send(storage, MouseEvent.MOUSE_DRAGGED, new Point(300, 60 - top), LEFT, 1);
        send(storage, MouseEvent.MOUSE_RELEASED, new Point(300, 60 - top), 0, 1);
        assertEquals(List.of("placed STORAGE"), heard);
        assertEquals(List.of(), clicked);
        PlanetTemplate added = edit.add(template, STORAGE, PlanetType.BARREN, wanted);
        runInTheWindow(() -> show(canvas, added, Set.of()));
        assertTrue(middle(4).distance(100, 60) < 45, () -> middle(4).toString());

        Parts.press(both, "Launchpad");
        assertEquals(List.of(LAUNCHPAD), clicked);
    }

    @Test
    void pointingAtALinkLightsItAndSaysWhatItTakes() {
        PlanetTemplate.Link link = template.links().getFirst();
        Point from = middle(link.from());
        Point to = middle(link.to());
        Point between = new Point((from.x + to.x) / 2, (from.y + to.y) / 2);
        BufferedImage plain = picture();

        runInTheWindow(() -> {
            String says = canvas.getToolTipText(Mouse.moving(canvas, Mouse.at(between.x, between.y)));
            assertTrue(says.startsWith("Link of level 0, "), says);
            Mouse.move(canvas, Mouse.at(between.x, between.y));
        });
        assertNotEquals(plain.getRGB(between.x, between.y), picture().getRGB(between.x, between.y));

        runInTheWindow(() -> Mouse.leave(canvas));
        assertTrue(same(plain, picture()));
    }

    @Test
    void highTechIsOnlyOfferedWhereItCanBeBuilt() {
        PlanetTemplatePalette palette = inTheWindow(() -> new PlanetTemplatePalette(icons, edit, canvas, kind -> {
        }));
        JButton highTech = (JButton) Parts.button(palette, "High-Tech Plant");

        runInTheWindow(() -> palette.show(PlanetType.GAS));
        assertFalse(highTech.isEnabled());
        assertTrue(highTech.getToolTipText().endsWith("Only for Barren and Temperate planets"));
        runInTheWindow(() -> palette.show(PlanetType.TEMPERATE));
        assertTrue(highTech.isEnabled());
        assertEquals("High-Tech Production Plant, 1,100 CPU, 400 power\nClick to add one, or drag it to its place",
                highTech.getToolTipText());
    }

    @Test
    void theColorsAreThoseOfTheOtherDrawing() {
        PlanetTemplatePainter painter = new PlanetTemplatePainter(canvas, icons);
        Color extractor = painter.hue(EXTRACTOR);

        assertEquals(3, Set.of(extractor, painter.hue(BASIC_FACTORY), painter.hue(LAUNCHPAD)).size());
        assertEquals(painter.hue(STORAGE), painter.hue(LAUNCHPAD));
    }
}
