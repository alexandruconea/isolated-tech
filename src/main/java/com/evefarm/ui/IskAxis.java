package com.evefarm.ui;

import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.ui.RectangleEdge;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

final class IskAxis extends NumberAxis {

    private static final int MOST_LABELS = 24;

    private double height;
    private double share = 1;

    IskAxis() {
        setAutoRangeIncludesZero(false);
        setNumberFormatOverride(new CompactIskNumberFormat(() -> getTickUnit().getSize()));
    }

    void useOnlyTheTop(double newShare) {
        share = newShare;
        fireChangeEvent();
    }

    Rectangle2D used(Rectangle2D area) {
        return new Rectangle2D.Double(area.getX(), area.getY(), area.getWidth(), area.getHeight() * share);
    }

    @Override
    public double valueToJava2D(double value, Rectangle2D area, RectangleEdge edge) {
        return super.valueToJava2D(value, used(area), edge);
    }

    @Override
    public double java2DToValue(double place, Rectangle2D area, RectangleEdge edge) {
        return super.java2DToValue(place, used(area), edge);
    }

    @Override
    protected void selectVerticalAutoTickUnit(Graphics2D g2, Rectangle2D dataArea, RectangleEdge edge) {
        height = dataArea.getHeight() * share;
        super.selectVerticalAutoTickUnit(g2, dataArea, edge);
    }

    @Override
    protected double estimateMaximumTickLabelHeight(Graphics2D g2) {
        return Math.max(super.estimateMaximumTickLabelHeight(g2) * 2, height / MOST_LABELS);
    }
}
