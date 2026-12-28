package com.evefarm.ui;

import com.evefarm.service.MarketComparison.Cell;
import com.evefarm.ui.column.Change;
import com.evefarm.ui.column.Numeric;
import com.evefarm.util.IskFormatter;

import java.util.Comparator;

record ComparedPrice(Double price, Change difference, boolean reference, String toolTip, boolean trusted)
        implements Comparable<ComparedPrice>, Numeric {

    private static final Comparator<ComparedPrice> ORDER = Comparator
            .comparing((ComparedPrice shown) -> shown.price != null && shown.trusted)
            .thenComparing(ComparedPrice::difference)
            .thenComparing(ComparedPrice::price, Comparator.nullsFirst(Comparator.naturalOrder()));

    static ComparedPrice of(Cell cell, String market, String against) {
        Change difference = new Change(cell.difference());
        boolean reference = market.equals(against);
        if (cell.price() == null) {
            return new ComparedPrice(null, difference, reference, "It has no price in " + market, true);
        }
        String toolTip = IskFormatter.format(cell.price()) + " in " + market;
        if (cell.difference() != null) {
            toolTip += difference.isGain() || difference.isLoss() ? ", " + percent(difference) + (difference.isGain()
                    ? " more than in " : " less than in ") + against : ", the same as in " + against;
        }
        return new ComparedPrice(cell.price(), difference, reference,
                cell.doubt() == null ? toolTip : toolTip + "\n" + cell.doubt(), cell.doubt() == null);
    }

    private static String percent(Change difference) {
        return difference.toString().substring(1);
    }

    @Override
    public int compareTo(ComparedPrice other) {
        return ORDER.compare(this, other);
    }

    @Override
    public String toString() {
        return price == null ? "" : IskFormatter.formatPlain(price);
    }
}
