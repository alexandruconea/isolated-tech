package com.evefarm.pictures;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.IndexColorModel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

final class Palette {

    private static final int MOST_COLORS = 256;
    private static final int KEPT_EXACTLY = 24;
    private static final int ROUNDS = 6;
    private static final int[] WHAT_EYES_SEE = {3, 6, 2};
    private static final double ALL_THE_SAME = 1e-6;

    private record Shade(int color, double weight) {

        private int channel(int channel) {
            return color >> 16 - 8 * channel & 0xff;
        }
    }

    private static final class Box {

        private final List<Shade> shades;
        private int widest;
        private double spread;

        private Box(List<Shade> shades) {
            this.shades = shades;
            for (int channel = 0; channel < WHAT_EYES_SEE.length; channel++) {
                double found = spreadOf(channel) * WHAT_EYES_SEE[channel];
                if (found > spread) {
                    spread = found;
                    widest = channel;
                }
            }
        }

        private double spreadOf(int channel) {
            double mean = mean(shades, channel);
            return shades.stream().mapToDouble(shade -> Math.pow(shade.channel(channel) - mean, 2) * shade.weight())
                    .sum();
        }

        private double spread() {
            return spread;
        }

        private List<Box> halves() {
            double middle = mean(shades, widest);
            Map<Boolean, List<Shade>> halves = shades.stream()
                    .collect(Collectors.partitioningBy(shade -> shade.channel(widest) <= middle));
            return halves.values().stream().map(Box::new).toList();
        }
    }

    static BufferedImage reduced(BufferedImage picture) {
        int width = picture.getWidth();
        int height = picture.getHeight();
        int[] points = picture.getRGB(0, 0, width, height, null, 0, width);
        Map<Integer, Integer> counts = new HashMap<>();
        for (int point : points) {
            counts.merge(point & 0xffffff, 1, Integer::sum);
        }
        int[] colors = counts.size() <= MOST_COLORS ? counts.keySet().stream().mapToInt(Integer::intValue).toArray()
                : chosen(counts);
        Map<Integer, Byte> places = new HashMap<>();
        counts.keySet().forEach(color -> places.put(color, (byte) nearest(colors, color)));
        BufferedImage reduced = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_INDEXED,
                new IndexColorModel(8, colors.length, colors, 0, false, -1, 0));
        byte[] indexed = ((DataBufferByte) reduced.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < points.length; i++) {
            indexed[i] = places.get(points[i] & 0xffffff);
        }
        return reduced;
    }

    private static int[] chosen(Map<Integer, Integer> counts) {
        List<Shade> shades = counts.entrySet().stream()
                .map(entry -> new Shade(entry.getKey(), Math.sqrt(entry.getValue()))).toList();
        List<Box> boxes = new ArrayList<>(List.of(new Box(shades)));
        while (boxes.size() < MOST_COLORS) {
            Box widest = Collections.max(boxes, Comparator.comparingDouble(Box::spread));
            if (widest.spread() < ALL_THE_SAME) {
                break;
            }
            boxes.remove(widest);
            boxes.addAll(widest.halves());
        }
        int[] colors = boxes.stream().mapToInt(box -> mean(box.shades)).toArray();
        for (int round = 0; round < ROUNDS; round++) {
            int[] before = colors.clone();
            shades.stream().collect(Collectors.groupingBy(shade -> nearest(before, shade.color())))
                    .forEach((place, near) -> colors[place] = mean(near));
        }
        counts.entrySet().stream().sorted(Map.Entry.<Integer, Integer>comparingByValue().reversed())
                .limit(KEPT_EXACTLY).forEach(entry -> colors[nearest(colors, entry.getKey())] = entry.getKey());
        return colors;
    }

    private static double mean(List<Shade> shades, int channel) {
        double sum = 0;
        double weight = 0;
        for (Shade shade : shades) {
            sum += shade.channel(channel) * shade.weight();
            weight += shade.weight();
        }
        return sum / weight;
    }

    private static int mean(List<Shade> shades) {
        return (int) Math.round(mean(shades, 0)) << 16 | (int) Math.round(mean(shades, 1)) << 8
                | (int) Math.round(mean(shades, 2));
    }

    private static int nearest(int[] colors, int wanted) {
        int nearest = 0;
        int least = Integer.MAX_VALUE;
        for (int i = 0; i < colors.length; i++) {
            int distance = 0;
            for (int channel = 0; channel < WHAT_EYES_SEE.length; channel++) {
                int shift = 16 - 8 * channel;
                int difference = (colors[i] >> shift & 0xff) - (wanted >> shift & 0xff);
                distance += WHAT_EYES_SEE[channel] * difference * difference;
            }
            if (distance < least) {
                least = distance;
                nearest = i;
            }
        }
        return nearest;
    }

    private Palette() {
    }
}
