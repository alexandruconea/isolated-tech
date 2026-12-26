package com.evefarm.ui;

import com.evefarm.model.PriceDay;
import com.evefarm.service.PriceTrend;

import java.util.List;

enum PricePeriod {
    TWO_WEEKS("2 weeks", 14),
    THREE_MONTHS("3 months", 91),
    SIX_MONTHS("6 months", 182),
    YEAR("1 year", 365),
    ALL("All", Integer.MAX_VALUE);

    private final String label;
    private final int days;

    PricePeriod(String label, int days) {
        this.label = label;
        this.days = days;
    }

    int days() {
        return days;
    }

    List<PriceDay> of(List<PriceDay> history) {
        return this == ALL || history.isEmpty() ? history
                : PriceTrend.since(history, history.getLast().day().minusDays(days));
    }

    String inWords() {
        return this == ALL ? "in all its days" : "in " + label;
    }

    @Override
    public String toString() {
        return label;
    }
}
