package com.evefarm.ui.scale;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DividersTest {

    @ParameterizedTest
    @CsvSource({"400, 1000, 2000, 0.5, 800, everything grew", "250, 1000, 1000, 0, 500, only the second side stretches",
            "750, 1000, 1000, 1, 500, only the first side stretches", "200, 1000, 1000, 0.45, 400, the first is small",
            "840, 1000, 1000, 0.45, 680, the second is small", "450, 1000, 1000, 0.45, 450, each has its part",
            "600, 1000, 1000, 0.45, 450, the first has more than its part",
            "800, 1000, 1000, 0, 900, the second gives half", "200, 1000, 1000, 1, 100, the first gives half",
            "1000, 1000, 1000, 0, 1000, the second was closed"})
    void inTwiceTheSizeADividerLeavesBothSidesWhatTheyNeed(int place, int length, int newLength, double weight,
                                                           int wanted, String how) {
        assertEquals(wanted, Dividers.moved(place, length, newLength, 2, weight), how);
    }

    @ParameterizedTest
    @CsvSource({"320, 3000, 1200, 0, 320, a list keeps its width", "320, 1200, 3000, 0, 320, also in a wide window",
            "880, 1200, 3000, 1, 2680, or on the other side", "1350, 3000, 1200, 0.45, 540, both sides give",
            "540, 1200, 3000, 0.45, 1350, and both get", "300, 3000, 1200, 0.45, 300, a small side gives nothing",
            "2800, 3000, 1200, 0.45, 1000, on neither side", "400, 1200, 1200, 0.7, 400, nothing has changed"})
    void inAnotherWindowTooADividerLeavesBothSidesWhatTheyNeed(int place, int length, int newLength, double weight,
                                                               int wanted, String how) {
        assertEquals(wanted, Dividers.moved(place, length, newLength, 1, weight), how);
    }
}
