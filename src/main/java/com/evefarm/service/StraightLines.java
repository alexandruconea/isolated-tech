package com.evefarm.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class StraightLines<T> {

    private static final int SWEEPS = 12;
    private static final double NOTICEABLE = 1e-9;

    private final List<List<T>> columns;
    private final Map<T, List<T>> linked;
    private final Map<T, Double> heights = new HashMap<>();

    private StraightLines(List<List<T>> columns, Map<T, List<T>> linked) {
        this.columns = columns.stream().<List<T>>map(ArrayList::new).toList();
        this.linked = linked;
        this.columns.forEach(this::place);
    }

    static <T> List<List<T>> order(List<List<T>> columns, Map<T, List<T>> linked) {
        StraightLines<T> lines = new StraightLines<>(columns, linked);
        for (int sweep = 0; sweep < SWEEPS; sweep++) {
            lines.columns.forEach(lines::followTheOthers);
        }
        lines.swapWhileShorter();
        return lines.columns;
    }

    private void place(List<T> column) {
        for (int i = 0; i < column.size(); i++) {
            heights.put(column.get(i), (i + 0.5) / column.size());
        }
    }

    private void followTheOthers(List<T> column) {
        Map<T, Double> wanted = new HashMap<>();
        column.forEach(node -> wanted.put(node, others(node).stream().mapToDouble(heights::get).average()
                .orElse(heights.get(node))));
        column.sort(Comparator.comparing(wanted::get));
        place(column);
    }

    private List<T> others(T node) {
        return linked.getOrDefault(node, List.of());
    }

    private void swapWhileShorter() {
        boolean shorter = true;
        while (shorter) {
            shorter = false;
            for (List<T> column : columns) {
                for (int first = 0; first < column.size(); first++) {
                    for (int second = first + 1; second < column.size(); second++) {
                        shorter |= swappedIfShorter(column, first, second);
                    }
                }
            }
        }
    }

    private boolean swappedIfShorter(List<T> column, int first, int second) {
        double before = length(column.get(first)) + length(column.get(second));
        swap(column, first, second);
        if (length(column.get(first)) + length(column.get(second)) < before - NOTICEABLE) {
            return true;
        }
        swap(column, first, second);
        return false;
    }

    private void swap(List<T> column, int first, int second) {
        double height = heights.get(column.get(first));
        heights.put(column.get(first), heights.get(column.get(second)));
        heights.put(column.get(second), height);
        Collections.swap(column, first, second);
    }

    private double length(T node) {
        double height = heights.get(node);
        return others(node).stream().mapToDouble(other -> Math.abs(height - heights.get(other))).sum();
    }
}
