package com.evefarm.ui.column;

import com.evefarm.util.IskFormatter;
import com.evefarm.util.Text;

import java.util.Comparator;
import java.util.Objects;

public final class Isk extends Number implements Comparable<Isk>, Signed {

    public static final Isk NONE = new Isk(null, false, null, false);

    private static final Comparator<Isk> ORDER = Comparator
            .comparing((Isk isk) -> isk.value != null && isk.doubt == null)
            .thenComparing(isk -> isk.value, Comparator.nullsFirst(Comparator.naturalOrder()));

    private final Double value;
    private final boolean signed;
    private final String doubt;
    private final boolean whole;

    private Isk(Double value, boolean signed, String doubt, boolean whole) {
        this.value = value;
        this.signed = signed;
        this.doubt = doubt;
        this.whole = whole;
    }

    public static Isk of(double value) {
        return new Isk(value, false, null, false);
    }

    public static Isk of(Double value) {
        return value == null ? NONE : new Isk(value, false, null, false);
    }

    public static Isk signed(double value) {
        return new Isk(value, true, null, false);
    }

    public static Isk signed(Double value) {
        return value == null ? NONE : new Isk(value, true, null, false);
    }

    public static Isk doubted(Double value, String doubt) {
        return value == null ? NONE : new Isk(value, false, doubt, false);
    }

    public Isk withoutCents() {
        return new Isk(value, signed, doubt, true);
    }

    public static String withUnit(String label) {
        if (label.contains("ISK")) {
            return label;
        }
        return label.endsWith(")") ? label.substring(0, label.length() - 1) + ", ISK)" : label + " (ISK)";
    }

    public boolean isEmpty() {
        return value == null;
    }

    public String doubt() {
        return doubt;
    }

    @Override
    public boolean isGain() {
        return signed && value != null && value > 0;
    }

    @Override
    public boolean isLoss() {
        return signed && value != null && value < 0;
    }

    @Override
    public int intValue() {
        return (int) doubleValue();
    }

    @Override
    public long longValue() {
        return (long) doubleValue();
    }

    @Override
    public float floatValue() {
        return (float) doubleValue();
    }

    @Override
    public double doubleValue() {
        return value == null ? 0 : value;
    }

    @Override
    public int compareTo(Isk other) {
        return ORDER.compare(this, other);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Isk isk && Objects.equals(value, isk.value) && signed == isk.signed
                && Objects.equals(doubt, isk.doubt) && whole == isk.whole;
    }

    @Override
    public int hashCode() {
        return Objects.hash(value, signed, doubt, whole);
    }

    @Override
    public String toString() {
        return value == null ? "" : whole ? Text.count(Math.round(value)) : IskFormatter.formatPlain(value);
    }
}
