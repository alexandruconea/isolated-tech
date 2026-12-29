package com.evefarm.service;

import com.evefarm.model.PlanetTemplate.Link;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

// buildings side by side, six around each one, every one linked to one that was there before
final class PlanetTemplateLayout {

    // EVE refuses anything nearer than 0.012
    static final double GAP = 0.0123;
    private static final double ROW = Math.sqrt(3) / 2;
    private static final int[][] AROUND = {{0, 1}, {1, -1}, {-1, 1}, {0, -1}, {1, 0}, {-1, 0}};

    private record Cell(int across, int up) {

        private Cell beside(int[] step) {
            return new Cell(across + step[0], up + step[1]);
        }

        private double x() {
            return across + up / 2.0;
        }

        private double y() {
            return up * ROW;
        }

        private double squaredTo(Cell other) {
            return Math.pow(x() - other.x(), 2) + Math.pow(y() - other.y(), 2);
        }
    }

    private record Place(Cell cell, int parent, int longest, int all, double off) {
    }

    private static final Comparator<Place> NEAREST = Comparator.comparingInt(Place::longest)
            .thenComparingInt(Place::all).thenComparingDouble(Place::off);

    private final List<Cell> cells = new ArrayList<>();
    private final List<Integer> parents = new ArrayList<>();
    private final Set<Cell> taken = new HashSet<>();

    // the stores stand in a row that grows to both sides, so the first is in the middle
    PlanetTemplateLayout(int stores) {
        for (int i = 0; i < stores; i++) {
            add(new Cell(i % 2 == 1 ? (i + 1) / 2 : -i / 2, 0), i == 0 ? -1 : Math.max(0, i - 2));
        }
    }

    private void add(Cell cell, int parent) {
        cells.add(cell);
        parents.add(parent);
        taken.add(cell);
    }

    // where the ways from the one building and to the other are the shortest
    int addBetween(int from, int to) {
        Place best = null;
        for (int parent = 0; parent < cells.size(); parent++) {
            int there = path(from, parent).size();
            int back = path(parent, to).size();
            for (int[] step : AROUND) {
                Cell cell = cells.get(parent).beside(step);
                if (!taken.contains(cell)) {
                    Place place = new Place(cell, parent, Math.max(there, back), there + back,
                            cell.squaredTo(cells.get(from)) + cell.squaredTo(cells.get(to)));
                    best = best == null || NEAREST.compare(place, best) < 0 ? place : best;
                }
            }
        }
        add(best.cell(), best.parent());
        return cells.size() - 1;
    }

    List<Integer> path(int from, int to) {
        List<Integer> up = toTheFirst(from);
        List<Integer> down = toTheFirst(to);
        int common = up.stream().filter(down::contains).findFirst().orElseThrow();
        List<Integer> path = new ArrayList<>(up.subList(0, up.indexOf(common) + 1));
        path.addAll(down.subList(0, down.indexOf(common)).reversed());
        return path;
    }

    private List<Integer> toTheFirst(int building) {
        return IntStream.iterate(building, at -> at >= 0, parents::get).boxed().toList();
    }

    List<Link> links() {
        return IntStream.range(1, cells.size()).mapToObj(i -> new Link(parents.get(i), i, 0)).toList();
    }

    double across(int building) {
        return cells.get(building).x() * GAP;
    }

    double up(int building) {
        return cells.get(building).y() * GAP;
    }
}
