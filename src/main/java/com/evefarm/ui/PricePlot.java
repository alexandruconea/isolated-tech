package com.evefarm.ui;

import com.evefarm.model.PriceDay;
import com.evefarm.service.PriceCurve;
import com.evefarm.service.PriceTrend.ForecastPoint;
import com.evefarm.service.PriceTrend.Point;
import com.evefarm.ui.base.UiColors;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.axis.ValueTick;
import org.jfree.chart.plot.CrosshairState;
import org.jfree.chart.plot.PlotRenderingInfo;
import org.jfree.chart.plot.PlotState;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.Range;
import org.jfree.data.xy.DefaultXYDataset;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Area;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

final class PricePlot extends XYPlot {

    static final double DAY = 24 * 60 * 60 * 1000.0;
    private static final double PRICES_ABOVE_VOLUME = 0.8;
    private static final double VOLUME = 0.15;
    private static final double BAR = 0.7;
    private static final int WIDEST_BAR = 22;
    private static final int ROUNDED_BAR = 6;
    private static final int LABEL_GAP = 8;
    private static final int RANGE_ALPHA = 34;
    private static final int FORECAST_ALPHA = 26;
    private static final Stroke PRICE_STROKE = new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke AVERAGE_STROKE = new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke FORECAST_STROKE = new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
            0f, new float[]{2f, 5f}, 0f);
    private static final Stroke DOT_STROKE = new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    private final IskAxis prices;
    private PriceCurve curve = PriceCurve.NONE;
    private Set<PriceLayer> layers = EnumSet.noneOf(PriceLayer.class);
    private double mostSold;

    private record Line(Color color, Stroke stroke, Path2D path) {
    }

    PricePlot() {
        this(new DateAxis("Scroll to zoom, drag to move, double-click to show everything",
                TimeZone.getTimeZone("UTC"), Locale.US), new IskAxis());
    }

    private PricePlot(DateAxis time, IskAxis prices) {
        super(new DefaultXYDataset(), time, prices, new XYLineAndShapeRenderer(true, false));
        this.prices = prices;
        time.setLowerMargin(0.01);
        time.setUpperMargin(0.01);
    }

    static double time(LocalDate day) {
        return day.toEpochDay() * DAY;
    }

    void show(PriceCurve newCurve, Set<PriceLayer> newLayers) {
        curve = newCurve;
        layers = newLayers;
        prices.useOnlyTheTop(isShown(PriceLayer.VOLUME) ? PRICES_ABOVE_VOLUME : 1);
        setDataset(dataset());
    }

    PriceCurve curve() {
        return curve;
    }

    boolean isShown(PriceLayer layer) {
        return layers.contains(layer);
    }

    private DefaultXYDataset dataset() {
        DefaultXYDataset dataset = new DefaultXYDataset();
        if (curve.isEmpty() || layers.isEmpty()) {
            return dataset;
        }
        boolean any = false;
        if (isShown(PriceLayer.PRICE)) {
            add(dataset, PriceLayer.PRICE.toString(), curve.days(), PriceDay::day, PriceDay::average);
            any = true;
        }
        if (isShown(PriceLayer.RANGE)) {
            add(dataset, "Lowest", curve.days(), PriceDay::day, PriceDay::lowest);
            add(dataset, "Highest", curve.days(), PriceDay::day, PriceDay::highest);
            any = true;
        }
        if (isShown(PriceLayer.SHORT_AVERAGE)) {
            add(dataset, PriceLayer.SHORT_AVERAGE.toString(), curve.shortAverage(), Point::day, Point::value);
            any = true;
        }
        if (isShown(PriceLayer.LONG_AVERAGE)) {
            add(dataset, PriceLayer.LONG_AVERAGE.toString(), curve.longAverage(), Point::day, Point::value);
            any = true;
        }
        if (isShown(PriceLayer.FORECAST)) {
            add(dataset, "Forecast, low", curve.forecast(), ForecastPoint::day, ForecastPoint::low);
            add(dataset, "Forecast, high", curve.forecast(), ForecastPoint::day, ForecastPoint::high);
            any = true;
        }
        if (!any) {
            add(dataset, PriceLayer.PRICE.toString(), curve.days(), PriceDay::day, PriceDay::average);
        }
        return dataset;
    }

    private static <T> void add(DefaultXYDataset dataset, String name, List<T> points, Function<T, LocalDate> day,
                                ToDoubleFunction<T> value) {
        dataset.addSeries(name, new double[][]{
                points.stream().mapToDouble(point -> time(day.apply(point))).toArray(),
                points.stream().mapToDouble(value).toArray()});
    }

    @Override
    protected void drawDomainGridlines(Graphics2D g2, Rectangle2D dataArea, List<ValueTick> ticks) {
        PictureBands.paint(g2, g -> super.drawDomainGridlines(g, dataArea, ticks));
    }

    @Override
    protected void drawRangeGridlines(Graphics2D g2, Rectangle2D dataArea, List<ValueTick> ticks) {
        PictureBands.paint(g2, g -> super.drawRangeGridlines(g, dataArea, ticks));
    }

    @Override
    public void draw(Graphics2D g2, Rectangle2D area, Point2D anchor, PlotState parentState, PlotRenderingInfo info) {
        super.draw(g2, area, anchor, parentState, info);
        if (info != null && isShown(PriceLayer.VOLUME) && mostSold > 0) {
            drawVolumeLabel(g2, info.getDataArea());
        }
    }

    private void drawVolumeLabel(Graphics2D g2, Rectangle2D dataArea) {
        String text = new CompactIskNumberFormat(1).format(mostSold);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setFont(prices.getTickLabelFont());
        g2.setPaint(prices.getTickLabelPaint());
        FontMetrics metrics = g2.getFontMetrics();
        g2.drawString(text, (float) (dataArea.getMinX() - LABEL_GAP - metrics.stringWidth(text)),
                (float) (dataArea.getMaxY() - dataArea.getHeight() * VOLUME
                        + (metrics.getAscent() - metrics.getDescent()) / 2.0));
    }

    @Override
    public boolean render(Graphics2D g2, Rectangle2D dataArea, int index, PlotRenderingInfo info,
                          CrosshairState crosshairState) {
        if (curve.isEmpty()) {
            return false;
        }
        Path2D volume = isShown(PriceLayer.VOLUME) ? volumeBars(dataArea) : new Path2D.Double();
        double top = dataArea.getMaxY() - dataArea.getHeight() * VOLUME;
        Color blue = PriceLayer.PRICE.color();
        Path2D range = isShown(PriceLayer.RANGE)
                ? between(curve.days(), PriceDay::day, PriceDay::lowest, PriceDay::highest, dataArea)
                : new Path2D.Double();
        Path2D guess = isShown(PriceLayer.FORECAST) && !curve.forecast().isEmpty()
                ? between(guesses(), ForecastPoint::day, ForecastPoint::low, ForecastPoint::high, dataArea)
                : new Path2D.Double();
        List<Line> lines = lines(dataArea);
        PictureBands.paint(g2, g -> {
            if (isShown(PriceLayer.VOLUME)) {
                g.setPaint(getRangeGridlinePaint());
                g.setStroke(getRangeGridlineStroke());
                g.draw(new Line2D.Double(dataArea.getMinX(), top, dataArea.getMaxX(), top));
                g.setPaint(PriceLayer.VOLUME.color());
                g.fill(volume);
            }
            g.setPaint(UiColors.withAlpha(blue, RANGE_ALPHA));
            g.fill(range);
            g.setPaint(UiColors.withAlpha(blue, FORECAST_ALPHA));
            g.fill(guess);
            for (Line line : lines) {
                g.setPaint(line.color());
                g.setStroke(line.stroke());
                g.draw(line.path());
            }
        });
        return true;
    }

    private List<Line> lines(Rectangle2D dataArea) {
        List<Line> lines = new ArrayList<>();
        if (isShown(PriceLayer.LONG_AVERAGE)) {
            lines.add(new Line(PriceLayer.LONG_AVERAGE.color(), AVERAGE_STROKE,
                    path(curve.longAverage(), Point::day, Point::value, dataArea)));
        }
        if (isShown(PriceLayer.SHORT_AVERAGE)) {
            lines.add(new Line(PriceLayer.SHORT_AVERAGE.color(), AVERAGE_STROKE,
                    path(curve.shortAverage(), Point::day, Point::value, dataArea)));
        }
        if (isShown(PriceLayer.PRICE)) {
            lines.add(new Line(PriceLayer.PRICE.color(), curve.days().size() == 1 ? DOT_STROKE : PRICE_STROKE,
                    path(curve.days(), PriceDay::day, PriceDay::average, dataArea)));
        }
        if (isShown(PriceLayer.FORECAST) && !curve.forecast().isEmpty()) {
            lines.add(new Line(PriceLayer.FORECAST.color(), FORECAST_STROKE,
                    path(guesses(), ForecastPoint::day, ForecastPoint::value, dataArea)));
        }
        return lines;
    }

    private List<ForecastPoint> guesses() {
        PriceDay last = curve.days().getLast();
        List<ForecastPoint> guesses = new ArrayList<>();
        guesses.add(new ForecastPoint(last.day(), last.average(), last.average(), last.average()));
        guesses.addAll(curve.forecast());
        return guesses;
    }

    private <T> Path2D path(List<T> points, Function<T, LocalDate> day, ToDoubleFunction<T> value,
                            Rectangle2D dataArea) {
        Path2D path = new Path2D.Double();
        for (T point : points) {
            addTo(path, x(day.apply(point), dataArea), y(value.applyAsDouble(point), dataArea));
        }
        if (points.size() == 1) {
            path.lineTo(path.getCurrentPoint().getX(), path.getCurrentPoint().getY());
        }
        return path;
    }

    private <T> Path2D between(List<T> points, Function<T, LocalDate> day, ToDoubleFunction<T> low,
                               ToDoubleFunction<T> high, Rectangle2D dataArea) {
        Path2D path = new Path2D.Double();
        for (T point : points) {
            addTo(path, x(day.apply(point), dataArea), y(high.applyAsDouble(point), dataArea));
        }
        for (T point : points.reversed()) {
            addTo(path, x(day.apply(point), dataArea), y(low.applyAsDouble(point), dataArea));
        }
        if (!points.isEmpty()) {
            path.closePath();
        }
        return path;
    }

    private static void addTo(Path2D path, double x, double y) {
        if (path.getCurrentPoint() == null) {
            path.moveTo(x, y);
        } else {
            path.lineTo(x, y);
        }
    }

    double x(LocalDate day, Rectangle2D dataArea) {
        return getDomainAxis().valueToJava2D(time(day), dataArea, getDomainAxisEdge());
    }

    double y(double price, Rectangle2D dataArea) {
        return prices.valueToJava2D(price, dataArea, getRangeAxisEdge());
    }

    private Path2D volumeBars(Rectangle2D dataArea) {
        Range shown = getDomainAxis().getRange();
        List<PriceDay> days = curve.days().stream().filter(day -> time(day.day()) >= shown.getLowerBound() - DAY / 2
                && time(day.day()) <= shown.getUpperBound() + DAY / 2).toList();
        mostSold = days.stream().mapToDouble(PriceDay::volume).max().orElse(0);
        Path2D bars = new Path2D.Double();
        if (mostSold <= 0) {
            return bars;
        }
        double width = Math.clamp(dataArea.getWidth() * DAY / shown.getLength() * BAR, 1, WIDEST_BAR);
        double fullHeight = dataArea.getHeight() * VOLUME;
        for (PriceDay day : days) {
            double height = Math.max(1, day.volume() / mostSold * fullHeight);
            bars.append(bar(x(day.day(), dataArea) - width / 2, dataArea.getMaxY() - height, width, height), false);
        }
        return bars;
    }

    private static java.awt.Shape bar(double x, double y, double width, double height) {
        if (width < ROUNDED_BAR || height < ROUNDED_BAR) {
            return new Rectangle2D.Double(x, y, width, height);
        }
        Area rounded = new Area(new RoundRectangle2D.Double(x, y, width, height + ROUNDED_BAR, ROUNDED_BAR,
                ROUNDED_BAR));
        rounded.intersect(new Area(new Rectangle2D.Double(x, y, width, height)));
        return rounded;
    }
}
