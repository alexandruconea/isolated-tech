package com.evefarm.ui;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PlanetTemplateLinks;
import com.evefarm.service.PlanetTemplateWork;
import com.evefarm.ui.base.Mouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Icon;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.List;

import static com.evefarm.service.PlanetTemplateFixtures.COOLANT;
import static com.evefarm.service.PlanetTemplateFixtures.WATER;
import static com.evefarm.service.PlanetTemplateFixtures.work;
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

class PlanetTemplateDrawingTest {

    private static final int WIDTH = 400;
    private static final int HEIGHT = 230;

    private final ItemIconService icons = mock(ItemIconService.class);
    private PlanetTemplateDrawing drawing;

    @BeforeEach
    void setUp() {
        when(icons.liveImage(any(), anyInt())).thenReturn(mock(Icon.class));
        runInTheWindow(() -> {
            drawing = new PlanetTemplateDrawing(icons);
            drawing.setSize(WIDTH, HEIGHT);
            show(work(COOLANT), 0);
        });
    }

    private void show(PlanetTemplateWork work, double perHead) {
        drawing.show(work, new PlanetTemplateLinks(work, 5_000, perHead), SavedPlanets.CHAINS);
    }

    private String said(int x, int y) {
        return inTheWindow(() -> drawing.getToolTipText(Mouse.moving(drawing, Mouse.at(x, y))));
    }

    private BufferedImage picture() {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        runInTheWindow(() -> {
            Graphics2D g = image.createGraphics();
            drawing.paint(g);
            g.dispose();
        });
        return image;
    }

    @Test
    void northIsUpAndEastIsToTheRight() {
        PlanetTemplate water = work(WATER).template();

        List<Point2D> flat = PlanetTemplateDrawing.flat(water);

        assertTrue(flat.get(5).getY() > flat.get(3).getY(), "farther from the north pole");
        assertTrue(flat.get(1).getX() > flat.get(0).getX());
        assertEquals(0.024 * Math.sin(1.612), flat.get(1).getX() - flat.get(0).getX(), 1e-3);
    }

    @Test
    void aColonyOverTheZeroMeridianStaysTogether() {
        String over = COOLANT.replace("\"Lo\": 0.000", "\"Lo\": 6.2712");

        List<Point2D> flat = PlanetTemplateDrawing.flat(work(over).template());

        assertTrue(flat.get(0).distance(flat.get(2)) < 0.03, flat::toString);
    }

    @Test
    void theBuildingsAreColoredByWhatTheyDo() {
        BufferedImage image = picture();

        Color launchpad = new Color(image.getRGB(WIDTH / 2, HEIGHT / 2));
        Color factory = new Color(image.getRGB(WIDTH / 2 - 52, HEIGHT / 2));
        assertTrue(launchpad.getGreen() > Math.max(launchpad.getRed(), launchpad.getBlue()), launchpad::toString);
        assertTrue(factory.getBlue() > Math.max(factory.getRed(), factory.getGreen()), factory::toString);
        assertEquals(0, image.getRGB(3, 3));
        PlanetTemplatePainter painter = new PlanetTemplatePainter(drawing, null);
        runInTheWindow(() -> assertNotEquals(painter.hue(null), painter.hue(PlanetBuilding.EXTRACTOR)));
    }

    @Test
    void pointingAtABuildingLightsItsRoutesAndSaysWhatItGets() {
        BufferedImage before = picture();
        runInTheWindow(() -> {
            assertEquals("""
                    Barren Launchpad
                    Gets Coolant (2 routes)
                    Sends Electrolytes (2 routes), Water (2 routes)""",
                    drawing.getToolTipText(Mouse.moving(drawing, Mouse.at(WIDTH / 2, HEIGHT / 2))));
            assertNull(drawing.getToolTipText(Mouse.moving(drawing, Mouse.at(2, 2))));
            Mouse.move(drawing, Mouse.at(WIDTH / 2, HEIGHT / 2));
        });
        BufferedImage pointed = picture();
        runInTheWindow(() -> Mouse.leave(drawing));

        assertTrue(differ(before, pointed));
        assertFalse(differ(before, picture()));
    }

    @Test
    void pointingAtALinkLightsItAndSaysWhatItTakesAndCarries() {
        int between = WIDTH / 2 - 26;
        BufferedImage before = picture();
        runInTheWindow(() -> Mouse.move(drawing, Mouse.at(between, HEIGHT / 2 + 4)));

        assertEquals("""
                Link of level 0, 60 km long on a planet of 5,000 km
                Takes 27 CPU and 19 power
                Carries 19 of 1,250 m³ an hour, 2%
                Coolant, Electrolytes, Water""", said(between, HEIGHT / 2 + 4));
        assertNull(said(between, HEIGHT / 2 + 12));
        BufferedImage pointed = picture();
        assertTrue(differ(before, pointed));
        assertNotEquals(before.getRGB(between, HEIGHT / 2), pointed.getRGB(between, HEIGHT / 2));
        assertEquals(before.getRGB(WIDTH / 2 + 26, HEIGHT / 2), pointed.getRGB(WIDTH / 2 + 26, HEIGHT / 2));
    }

    @Test
    void whatALinkCarriesIsSaidAsFarAsItIsKnown() {
        PlanetTemplateWork alone = work("""
                {"P": [{"T": 2848, "La": 1.5, "Lo": 0, "H": 10, "S": 2268}, {"T": 2544, "La": 1.5, "Lo": 0.012}],
                 "L": [{"S": 1, "D": 2, "Lv": 1}], "R": [{"P": [1, 2], "T": 2268, "Q": 1}]}""");
        runInTheWindow(() -> show(alone, 0));
        assertTrue(said(WIDTH / 2, HEIGHT / 2).endsWith("Can carry 2,500 m³ an hour\nAqueous Liquids"));

        runInTheWindow(() -> show(alone, 1_000));
        assertTrue(said(WIDTH / 2, HEIGHT / 2).contains("Carries about "), said(WIDTH / 2, HEIGHT / 2));
        runInTheWindow(() -> show(alone, 1));
        assertTrue(said(WIDTH / 2, HEIGHT / 2).contains(", under 1%"), said(WIDTH / 2, HEIGHT / 2));

        PlanetTemplateWork unused = work(COOLANT.replaceAll("(?s)\"R\": .*]}", "\"R\": []}"));
        runInTheWindow(() -> show(unused, 0));
        assertTrue(said(WIDTH / 2 - 26, HEIGHT / 2).endsWith("power\nNo route goes through it"));
    }

    private static boolean differ(BufferedImage one, BufferedImage other) {
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                if (one.getRGB(x, y) != other.getRGB(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void anExtractorSaysHowManyHeadsItHas() {
        assertEquals("Barren Extractor Control Unit, 10 extractor heads: Aqueous Liquids",
                PlanetTemplateDrawing.describe(work(WATER), SavedPlanets.CHAINS, 0));
    }

    @Test
    void beforeATemplateIsShownNothingIsDrawn() {
        runInTheWindow(() -> {
            PlanetTemplateDrawing empty = new PlanetTemplateDrawing(icons);
            empty.setSize(WIDTH, HEIGHT);
            assertNull(empty.getToolTipText(Mouse.moving(empty, Mouse.at(5, 5))));
            BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
            empty.paint(image.createGraphics());
            assertEquals(0, image.getRGB(WIDTH / 2, HEIGHT / 2));
        });
    }
}
