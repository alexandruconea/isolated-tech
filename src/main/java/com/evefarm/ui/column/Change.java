package com.evefarm.ui.column;

import java.util.Comparator;
import java.util.Locale;

public record Change(Double share) implements Comparable<Change>, Numeric, Signed {

    private static final double STEADY = 0.0005;
    private static final Comparator<Change> ORDER =
            Comparator.comparing(Change::share, Comparator.nullsFirst(Comparator.naturalOrder()));

    @Override
    public boolean isGain() {
        return share != null && share > STEADY;
    }

    @Override
    public boolean isLoss() {
        return share != null && share < -STEADY;
    }

    public String inWords() {
        return share == null ? "" : !isGain() && !isLoss() ? "unchanged"
                : String.format(Locale.US, "%s %.1f%%", isGain() ? "up" : "down", Math.abs(share) * 100);
    }

    @Override
    public int compareTo(Change other) {
        return ORDER.compare(this, other);
    }

    @Override
    public String toString() {
        return share == null ? "" : String.format(Locale.US, "%+.1f%%", share * 100);
    }
}
