package com.evefarm.ui;

import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Place;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetTemplateViewTest {

    private static final double GAP = 0.0123;
    private static final int EDGE = 40;

    private final PlanetTemplateView view = new PlanetTemplateView();

    @BeforeEach
    void setUp() {
        view.resize(600, 400);
    }

    private static Building at(double latitude, double longitude) {
        return new Building(2544, latitude, longitude, 0, null);
    }

    private static void near(double x, double y, Point2D point) {
        assertEquals(x, point.getX(), 0.01, point::toString);
        assertEquals(y, point.getY(), 0.01, point::toString);
    }

    @Test
    void aSmallColonyIsShownAtTheUsualSizeInTheMiddle() {
        view.fit(List.of(at(1.2, 2), at(1.2 + GAP, 2)), EDGE);

        near(300, 200 - view.step() / 2, view.screen(new Place(1.2, 2)));
        near(300, 200 + view.step() / 2, view.screen(new Place(1.2 + GAP, 2)));
        double step = view.step();
        view.fit(List.of(), EDGE);
        assertEquals(step, view.step());
    }

    @Test
    void aLargeOneIsMadeToFit() {
        List<Building> buildings = List.of(at(1.5, 0.01), at(1.52, 6.28), at(1.5, 0.12));
        view.fit(buildings, EDGE);

        assertTrue(buildings.stream().allMatch(building -> view.shows(building.place(), EDGE - 1)));
        assertFalse(view.shows(new Place(1.5, 0.3), 0));
        assertEquals(600 - 2 * EDGE, view.screen(new Place(1.5, 0.12)).distance(view.screen(new Place(1.5, 6.28))), 1);
    }

    @Test
    void nearThePolesTheMeridiansAreNarrower() {
        view.fit(List.of(at(0.6, 1)), EDGE);

        double east = view.screen(new Place(0.6, 1 + GAP / Math.sin(0.6))).getX() - 300;
        assertEquals(view.step(), east, 0.01);
    }

    @Test
    void aPointAndItsPlaceAreTheSameThing() {
        view.fit(List.of(at(1.1, 1.4)), EDGE);

        near(120, 333, view.screen(view.place(new Point2D.Double(120, 333))));
        assertEquals(0.05, view.place(new Point2D.Double(0, -1e7)).latitude());
    }

    @Test
    void zoomingKeepsWhatIsUnderThePointer() {
        Point2D pointer = new Point2D.Double(450, 90);
        Place under = view.place(pointer);
        double step = view.step();

        view.zoom(pointer, 1.5);
        assertEquals(step * 1.5, view.step(), 1e-6);
        near(450, 90, view.screen(under));
        view.zoom(pointer, 1e6);
        double most = view.step();
        view.zoom(pointer, 2);
        assertEquals(most, view.step(), 1e-6);
        view.zoom(pointer, 1e-9);
        assertTrue(view.step() > 10 && view.step() < step);
        near(450, 90, view.screen(under));
    }

    @Test
    void itGrowsWithTheAppAroundItsMiddle() {
        Place middle = view.place(new Point2D.Double(300, 200));
        double step = view.step();
        view.grow(1.5);

        assertEquals(step * 1.5, view.step(), 1e-6);
        near(300, 200, view.screen(middle));
    }

    @Test
    void itIsDraggedAlong() {
        Place place = view.place(new Point2D.Double(100, 100));
        view.pan(30, -20);

        near(130, 80, view.screen(place));
    }
}
