package com.evefarm.ui;

import java.text.FieldPosition;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.util.Locale;
import java.util.function.DoubleSupplier;

final class CompactIskNumberFormat extends NumberFormat {

    private static final int MOST_DECIMALS = 4;
    private static final double ROUNDING = 1e-9;

    private final int decimals;
    private final transient DoubleSupplier step;

    CompactIskNumberFormat() {
        this(1);
    }

    CompactIskNumberFormat(int decimals) {
        this.decimals = decimals;
        this.step = null;
    }

    CompactIskNumberFormat(DoubleSupplier step) {
        this.decimals = 1;
        this.step = step;
    }

    @Override
    public StringBuffer format(double number, StringBuffer toAppendTo, FieldPosition pos) {
        return toAppendTo.append(compactFormat(number));
    }

    @Override
    public StringBuffer format(long number, StringBuffer toAppendTo, FieldPosition pos) {
        return toAppendTo.append(compactFormat((double) number));
    }

    @Override
    public Number parse(String source, ParsePosition parsePosition) {
        return null;
    }

    private String compactFormat(double value) {
        double abs = Math.abs(value);
        double divisor;
        String suffix;
        if (abs >= 1_000_000_000_000d) {
            divisor = 1_000_000_000_000d;
            suffix = "T";
        } else if (abs >= 1_000_000_000d) {
            divisor = 1_000_000_000d;
            suffix = "B";
        } else if (abs >= 1_000_000d) {
            divisor = 1_000_000d;
            suffix = "M";
        } else if (abs >= 1_000d) {
            divisor = 1_000d;
            suffix = "K";
        } else {
            divisor = 1d;
            suffix = "";
        }
        int shown = step == null ? decimals : Math.max(decimals, decimalsOf(step.getAsDouble() / divisor));
        String number = String.format(Locale.US, "%,." + shown + "f", value / divisor);
        if (number.contains(".")) {
            number = number.replaceAll("0+$", "").replaceAll("\\.$", "");
        }
        return number + suffix;
    }

    private static int decimalsOf(double step) {
        return step <= 0 ? 0 : (int) Math.clamp(-Math.floor(Math.log10(step) + ROUNDING), 0, MOST_DECIMALS);
    }
}
