package com.evefarm.ui;

import com.evefarm.service.PlanetScheme.Item;
import com.evefarm.service.PlanetScheme.Node;
import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetDiagramPlacesTest {

    private static final int[] WANTED = {100, 180, 200, 170};
    private static final List<List<Node>> COLUMNS = List.of(column(0, 8), column(100, 15), column(200, 24),
            column(300, 5));

    private static List<Node> column(int firstId, int count) {
        return IntStream.range(firstId, firstId + count).<Node>mapToObj(Item::new).toList();
    }

    private static void nothingOverlapsOrLeaves(Dimension size) {
        PlanetDiagramPlaces places = PlanetDiagramPlaces.of(COLUMNS, WANTED, size.width, size.height);
        List<Rectangle> all = new ArrayList<>(places.nodes().values());

        assertEquals(52, all.size());
        assertEquals(4, places.heads().size());
        Rectangle everything = new Rectangle(size);
        for (int i = 0; i < all.size(); i++) {
            assertTrue(everything.contains(all.get(i)), all.get(i) + " in " + size);
            for (int j = i + 1; j < all.size(); j++) {
                assertFalse(all.get(i).intersects(all.get(j)), all.get(i) + " over " + all.get(j));
            }
        }
        places.heads().forEach(head -> assertTrue(all.stream().noneMatch(head::intersects)));
    }

    @Test
    void everythingFitsFromTheLeastSizeUp() {
        Dimension least = PlanetDiagramPlaces.least(COLUMNS, WANTED);

        nothingOverlapsOrLeaves(least);
        nothingOverlapsOrLeaves(new Dimension(1_500, 820));
        nothingOverlapsOrLeaves(new Dimension(2_560, 1_400));
    }

    @Test
    void theWidestColumnsAreTheOnesThatShrink() {
        int left = 2 * PlanetDiagramPlaces.EDGE + 3 * 24;
        PlanetDiagramPlaces places = PlanetDiagramPlaces.of(COLUMNS, WANTED, left + 100 + 170 + 170 + 170, 800);

        assertEquals(List.of(100, 170, 170, 170), COLUMNS.stream()
                .map(column -> places.nodes().get(column.getFirst()).width).toList());
    }

    @Test
    void theColumnsReachBothEdges() {
        PlanetDiagramPlaces places = PlanetDiagramPlaces.of(COLUMNS, WANTED, 1_400, 800);

        assertEquals(PlanetDiagramPlaces.EDGE, places.nodes().get(COLUMNS.getFirst().getFirst()).x);
        Rectangle last = places.nodes().get(COLUMNS.getLast().getFirst());
        assertEquals(1_400 - PlanetDiagramPlaces.EDGE, last.getMaxX(), 3);
    }

    @Test
    void whatIsUnderThePointerIsFound() {
        PlanetDiagramPlaces places = PlanetDiagramPlaces.of(COLUMNS, WANTED, 1_400, 800);
        Node wanted = COLUMNS.get(2).get(7);
        Rectangle place = places.nodes().get(wanted);

        assertEquals(wanted, places.at(new Point((int) place.getCenterX(), (int) place.getCenterY())));
        assertNull(places.at(new Point(place.x - 10, place.y)));
        assertNull(places.at(new Point(-1, -1)));
    }
}
