package com.evefarm.ui;

import com.evefarm.model.LpTargets;
import com.evefarm.util.IskFormatter;

final class LpTargetText {

    private static final String NO_CENTS = ".00";

    static String of(double iskPerLp) {
        String amount = IskFormatter.formatPlain(iskPerLp);
        return (amount.endsWith(NO_CENTS) ? amount.substring(0, amount.length() - NO_CENTS.length()) : amount)
                + " ISK/LP";
    }

    static String of(LpTargets.Worth worth) {
        return worth.iskPerLp() == null ? "your ISK/LP targets" : of(worth.iskPerLp());
    }

    private LpTargetText() {
    }
}
