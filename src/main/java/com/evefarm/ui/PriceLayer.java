package com.evefarm.ui;

import java.awt.Color;

enum PriceLayer {
    PRICE("Average price", "What was paid on average each day", true),
    SHORT_AVERAGE("5-day average", "The average of the last 5 days, which follows the price closely", true),
    LONG_AVERAGE("20-day average", "The average of the last 20 days, which shows where the price is heading", true),
    RANGE("Lowest to highest", "Between the lowest and the highest price paid each day", true),
    VOLUME("Volume", "How many were sold each day", true),
    FORECAST("Forecast", "Where the price would be in the next 5 days if it kept going like in the last 14. "
            + "It is only a guess", false);

    private final String label;
    private final String description;
    private final boolean shownAtFirst;

    PriceLayer(String label, String description, boolean shownAtFirst) {
        this.label = label;
        this.description = description;
        this.shownAtFirst = shownAtFirst;
    }

    String description() {
        return description;
    }

    boolean isShownAtFirst() {
        return shownAtFirst;
    }

    Color color() {
        StarMapColors colors = StarMapColors.ofTheme();
        return switch (this) {
            case PRICE, FORECAST -> colors.hue(StarMapColors.BLUE);
            case SHORT_AVERAGE -> colors.hue(StarMapColors.ORANGE);
            case LONG_AVERAGE -> colors.hue(StarMapColors.AQUA);
            case RANGE -> colors.faded(colors.hue(StarMapColors.BLUE), 0.45);
            case VOLUME -> colors.quiet();
        };
    }

    @Override
    public String toString() {
        return label;
    }
}
