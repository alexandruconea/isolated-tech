package com.evefarm.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

final class RoundTrip {

    static int jumps(int[][] jumps, Collection<Integer> stops) {
        List<Integer> round = nearestFirst(jumps, stops);
        boolean shorter = true;
        while (shorter) {
            shorter = false;
            for (int from = 1; from < round.size() - 1; from++) {
                for (int to = from + 1; to < round.size(); to++) {
                    int before = length(jumps, round);
                    Collections.reverse(round.subList(from, to + 1));
                    if (length(jumps, round) < before) {
                        shorter = true;
                    } else {
                        Collections.reverse(round.subList(from, to + 1));
                    }
                }
            }
        }
        return length(jumps, round);
    }

    private static List<Integer> nearestFirst(int[][] jumps, Collection<Integer> stops) {
        List<Integer> left = new ArrayList<>(stops);
        List<Integer> round = new ArrayList<>();
        while (!left.isEmpty()) {
            int nearest = 0;
            for (int i = 1; i < left.size() && !round.isEmpty(); i++) {
                int[] from = jumps[round.getLast()];
                if (from[left.get(i)] < from[left.get(nearest)]) {
                    nearest = i;
                }
            }
            round.add(left.remove(nearest));
        }
        return round;
    }

    private static int length(int[][] jumps, List<Integer> round) {
        int length = 0;
        for (int i = 0; i < round.size(); i++) {
            length += jumps[round.get(i)][round.get((i + 1) % round.size())];
        }
        return length;
    }

    private RoundTrip() {
    }
}
