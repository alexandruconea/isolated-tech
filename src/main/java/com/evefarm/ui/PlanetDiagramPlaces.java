package com.evefarm.ui;

import com.evefarm.service.PlanetScheme.Node;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.evefarm.ui.scale.Scale.px;

record PlanetDiagramPlaces(Map<Node, Rectangle> nodes, List<Rectangle> heads) {

    static final int EDGE = 12;
    private static final int HEAD = 30;
    private static final int LEAST_GAP = 24;
    private static final int LEAST_WIDTH = 132;
    private static final int LEAST_STEP = 21;
    private static final int MOST_HEIGHT = 28;
    private static final int BETWEEN = 3;

    static PlanetDiagramPlaces of(List<List<Node>> columns, int[] wanted, int width, int height) {
        int edge = px(EDGE);
        int head = px(HEAD);
        int gaps = Math.max(1, columns.size() - 1);
        int[] widths = shrunk(wanted, width - 2 * edge - gaps * px(LEAST_GAP));
        int gap = Math.max(px(LEAST_GAP), (width - 2 * edge - IntStream.of(widths).sum()) / gaps);
        double room = height - head - edge;
        int tall = Math.clamp(Math.round(room / longest(columns)) - px(BETWEEN), 1, px(MOST_HEIGHT));
        Map<Node, Rectangle> nodes = new LinkedHashMap<>();
        List<Rectangle> heads = new ArrayList<>();
        int left = edge;
        for (int column = 0; column < columns.size(); column++) {
            List<Node> rows = columns.get(column);
            heads.add(new Rectangle(left, 0, widths[column] + (column == gaps ? 0 : gap - edge), head));
            for (int row = 0; row < rows.size(); row++) {
                int middle = (int) Math.round(head + room * (row + 0.5) / rows.size());
                nodes.put(rows.get(row), new Rectangle(left, middle - tall / 2, widths[column], tall));
            }
            left += widths[column] + gap;
        }
        return new PlanetDiagramPlaces(nodes, heads);
    }

    static Dimension least(List<List<Node>> columns, int[] wanted) {
        int gaps = Math.max(1, columns.size() - 1);
        return new Dimension(2 * px(EDGE) + gaps * px(LEAST_GAP)
                + IntStream.of(wanted).map(width -> Math.min(width, px(LEAST_WIDTH))).sum(),
                px(HEAD) + px(EDGE) + longest(columns) * px(LEAST_STEP));
    }

    private static int longest(List<List<Node>> columns) {
        return columns.stream().mapToInt(List::size).max().orElse(1);
    }

    private static int[] shrunk(int[] wanted, int room) {
        int most = Math.max(px(LEAST_WIDTH), IntStream.of(wanted).max().orElse(0));
        while (most > px(LEAST_WIDTH) && sum(wanted, most) > room) {
            most--;
        }
        int widest = most;
        return IntStream.of(wanted).map(width -> Math.min(width, widest)).toArray();
    }

    private static int sum(int[] wanted, int most) {
        return IntStream.of(wanted).map(width -> Math.min(width, most)).sum();
    }

    Node at(Point point) {
        return nodes.entrySet().stream().filter(place -> place.getValue().contains(point)).map(Map.Entry::getKey)
                .findFirst().orElse(null);
    }
}
