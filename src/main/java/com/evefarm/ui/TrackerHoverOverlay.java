package com.evefarm.ui;

import com.evefarm.util.DateUtil;
import com.formdev.flatlaf.FlatLaf;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.panel.AbstractOverlay;
import org.jfree.chart.panel.Overlay;
import org.jfree.chart.plot.XYPlot;
import org.jfree.data.time.TimeSeriesCollection;

import javax.swing.Timer;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Toolkit;
import java.awt.geom.Rectangle2D;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

final class TrackerHoverOverlay extends AbstractOverlay implements Overlay {

    private static final int REVEAL_MILLIS = 500;

    private final CompactIskNumberFormat valueFormat = new CompactIskNumberFormat(2);
    private int item = -1;
    private int mouseY;
    private double reveal = 1;
    private Timer revealTimer;

    void hover(int item, int mouseY) {
        if (item != this.item || (item >= 0 && mouseY != this.mouseY)) {
            this.item = item;
            this.mouseY = mouseY;
            fireOverlayChanged();
        }
    }

    void clearHover() {
        hover(-1, 0);
    }

    void startReveal() {
        if (revealTimer != null) {
            revealTimer.stop();
        }
        long start = System.nanoTime();
        reveal = 0;
        revealTimer = new Timer(15, e -> {
            Toolkit.getDefaultToolkit().sync();
            double progress = Math.min(1, (System.nanoTime() - start) / 1_000_000.0 / REVEAL_MILLIS);
            reveal = 1 - Math.pow(1 - progress, 3);
            if (progress >= 1) {
                ((Timer) e.getSource()).stop();
            }
            fireOverlayChanged();
        });
        revealTimer.start();
        fireOverlayChanged();
    }

    @Override
    public void paintOverlay(Graphics2D g2, ChartPanel chartPanel) {
        Rectangle2D area = chartPanel.getScreenDataArea();
        if (area == null || area.isEmpty() || chartPanel.getChart() == null) {
            return;
        }
        XYPlot plot = chartPanel.getChart().getXYPlot();
        Graphics2D g = (Graphics2D) g2.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            if (reveal < 1) {
                double revealed = area.getWidth() * reveal;
                ((ChartView) chartPanel).cover(g, new Rectangle2D.Double(area.getX() + revealed, area.getY(),
                        area.getWidth() - revealed + 1, area.getHeight()));
            } else if (item >= 0) {
                paintHover(g, plot, area, chartPanel.getBackground());
            }
        } finally {
            g.dispose();
        }
    }

    private void paintHover(Graphics2D g, XYPlot plot, Rectangle2D area, Color background) {
        if (!(plot.getDataset() instanceof TimeSeriesCollection dataset) || dataset.getSeriesCount() == 0
                || item >= dataset.getItemCount(0)) {
            return;
        }
        double x = plot.getDomainAxis().valueToJava2D(dataset.getXValue(0, item), area, plot.getDomainAxisEdge());
        if (x < area.getMinX() || x > area.getMaxX()) {
            return;
        }
        Shape clip = g.getClip();
        g.clip(area);
        ChartHover.paintLine(g, area, x);
        List<ChartHover.Row> rows = new ArrayList<>();
        for (int series = 0; series < dataset.getSeriesCount(); series++) {
            double value = dataset.getYValue(series, item);
            if (Double.isNaN(value)) {
                continue;
            }
            String name = String.valueOf(dataset.getSeriesKey(series));
            Color color = TrackerChartFactory.colorFor(name, FlatLaf.isLafDark());
            rows.add(new ChartHover.Row(name, valueFormat.format(value), color));
            ChartHover.paintDot(g, x, plot.getRangeAxis().valueToJava2D(value, area, plot.getRangeAxisEdge()), color,
                    background);
        }
        g.setClip(clip);
        String title = DateUtil.format(Instant.ofEpochMilli(
                dataset.getSeries(0).getTimePeriod(item).getFirstMillisecond()));
        ChartHover.paintBox(g, area, x, mouseY, title, rows, background);
    }
}
