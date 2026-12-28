package com.evefarm.ui;

import com.evefarm.model.SolarSystem;

import java.util.Locale;

record Security(double value) implements Comparable<Security> {

    static Security of(double security) {
        return new Security(SolarSystem.rounded(security));
    }

    @Override
    public int compareTo(Security other) {
        return Double.compare(value, other.value);
    }

    @Override
    public String toString() {
        return String.format(Locale.US, "%.1f", value);
    }
}
