package com.evefarm.util;

import java.util.List;
import java.util.OptionalInt;
import java.util.stream.IntStream;

public final class RomanNumerals {

    private static final List<String> UNITS = List.of("", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX");
    private static final int LARGEST = 39;

    public static String of(int number) {
        return number < 1 || number > LARGEST ? String.valueOf(number)
                : "X".repeat(number / 10) + UNITS.get(number % 10);
    }

    public static OptionalInt parse(String text) {
        return IntStream.rangeClosed(1, LARGEST).filter(number -> of(number).equalsIgnoreCase(text)).findFirst();
    }

    private RomanNumerals() {
    }
}
