package com.evefarm.ui.scale;

import javax.swing.JSplitPane;

// where a divider goes when the room changes, or the size of what is on its sides
public final class Dividers {

    public static int length(JSplitPane split) {
        return split.getOrientation() == JSplitPane.HORIZONTAL_SPLIT ? split.getWidth() : split.getHeight();
    }

    // a small side keeps its size while the other one can give, but neither gives more than half of its part
    public static int moved(int place, int length, int newLength, double grown, double weight) {
        double firstKept = place * grown;
        double secondKept = newLength - (length - place) * grown;
        double wanted = weight == 0 ? firstKept : weight == 1 ? secondKept : Math.clamp(weight * newLength,
                Math.min(firstKept, secondKept), Math.max(firstKept, secondKept));
        double half = newLength / 2.0 / length;
        return (int) Math.round(Math.clamp(wanted, Math.min(firstKept, place * half),
                Math.max(secondKept, newLength - (length - place) * half)));
    }

    private Dividers() {
    }
}
