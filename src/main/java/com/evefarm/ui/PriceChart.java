package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.PriceDay;
import com.evefarm.service.PriceCurve;
import com.evefarm.service.PriceTrend.ForecastPoint;
import com.evefarm.service.PriceTrend.Point;
import com.evefarm.ui.base.IconRow;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.util.IskFormatter;
import com.evefarm.util.Text;
import com.formdev.flatlaf.ui.FlatUIUtils;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.panel.AbstractOverlay;
import org.jfree.chart.panel.Overlay;
import org.jfree.chart.ui.RectangleInsets;
import org.jfree.data.Range;

import javax.swing.Icon;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class PriceChart extends CardPanel {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US);
    private static final double ROOM_AFTER = 0.02;
    private static final String NOTHING_HIDDEN = "none";

    private final transient SettingsDao settings;
    private final transient PricePlot plot = new PricePlot();
    private final transient Hover hover = new Hover();
    private final ChartView view;
    private final transient ChartTimeNavigator navigator;
    private final Map<PriceLayer, JCheckBox> boxes = new EnumMap<>(PriceLayer.class);
    private boolean moving;

    PriceChart(SettingsDao settings, Runnable onLeft) {
        super(new BorderLayout());
        this.settings = settings;
        JFreeChart chart = new JFreeChart(null, JFreeChart.DEFAULT_TITLE_FONT, plot, false);
        ChartStyle style = ChartStyle.current("Table.background");
        style.apply(chart, plot);
        plot.setAxisOffset(new RectangleInsets(4, 4, 4, 4));
        plot.setNoDataMessageFont(style.uiFont());
        plot.setNoDataMessagePaint(style.mutedInk());
        view = new ChartView(chart, new Dimension(600, 320));
        view.setBackground(style.background());
        view.setDisplayToolTips(false);
        view.addOverlay(hover);
        navigator = new ChartTimeNavigator(view, () -> {
            hover.clear();
            if (!moving) {
                onLeft.run();
            }
        });
        navigator.install();
        MouseAdapter pointer = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                hover.show(dayAt(e), e.getY());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover.clear();
            }
        };
        view.addMouseListener(pointer);
        view.addMouseMotionListener(pointer);
        add(view, BorderLayout.CENTER);
        add(legend(), BorderLayout.SOUTH);
    }

    private JPanel legend() {
        Set<PriceLayer> hidden = hidden(settings.getOrDefault(SettingsDao.PRICE_HISTORY_HIDDEN, ""));
        JPanel legend = new JPanel(new WrapFlowLayout(12, 2));
        legend.setOpaque(false);
        for (PriceLayer layer : PriceLayer.values()) {
            JCheckBox box = new JCheckBox(layer.toString(), !hidden.contains(layer));
            box.setIcon(IconRow.of(UIManager.getIcon("CheckBox.icon"), new Key(layer)));
            box.setToolTipText(layer.description());
            box.setOpaque(false);
            box.addActionListener(e -> layersChanged());
            boxes.put(layer, box);
            legend.add(box);
        }
        return legend;
    }

    static Set<PriceLayer> hidden(String saved) {
        return Arrays.stream(PriceLayer.values()).filter(layer -> saved.isBlank() ? !layer.isShownAtFirst()
                        : List.of(saved.split(",")).contains(layer.name()))
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(PriceLayer.class)));
    }

    private Set<PriceLayer> shown() {
        Set<PriceLayer> shown = EnumSet.noneOf(PriceLayer.class);
        boxes.forEach((layer, box) -> {
            if (box.isSelected()) {
                shown.add(layer);
            }
        });
        return shown;
    }

    private void layersChanged() {
        String hidden = boxes.entrySet().stream().filter(layer -> !layer.getValue().isSelected())
                .map(layer -> layer.getKey().name()).collect(Collectors.joining(","));
        settings.set(SettingsDao.PRICE_HISTORY_HIDDEN, hidden.isEmpty() ? NOTHING_HIDDEN : hidden);
        hover.clear();
        plot.show(plot.curve(), shown());
        moving = true;
        navigator.fitValues();
        moving = false;
    }

    void say(String text) {
        plot.setNoDataMessage(text);
    }

    void show(PriceCurve curve, PricePeriod period) {
        hover.clear();
        plot.show(curve, shown());
        if (curve.isEmpty()) {
            navigator.showAll();
        } else {
            navigator.jumpInto(range(period));
        }
    }

    void refresh(PriceCurve curve) {
        hover.clear();
        plot.show(curve, shown());
        moving = true;
        navigator.fitValues();
        moving = false;
    }

    void glideTo(PricePeriod period) {
        if (!plot.curve().isEmpty()) {
            moving = true;
            navigator.glideInto(range(period));
            moving = false;
        }
    }

    private Range range(PricePeriod period) {
        double last = PricePlot.time(plot.isShown(PriceLayer.FORECAST) && !plot.curve().forecast().isEmpty()
                ? plot.curve().forecast().getLast().day() : plot.curve().days().getLast().day());
        double length = period.days() * PricePlot.DAY;
        return new Range(last - length, last + length * ROOM_AFTER);
    }

    private LocalDate dayAt(MouseEvent e) {
        Rectangle2D area = view.getScreenDataArea();
        if (area == null || !area.contains(e.getPoint())) {
            return null;
        }
        double time = plot.getDomainAxis().java2DToValue(e.getX(), area, plot.getDomainAxisEdge());
        return nearest(plot.curve(), plot.isShown(PriceLayer.FORECAST), time);
    }

    static LocalDate nearest(PriceCurve curve, boolean forecastToo, double time) {
        Stream<LocalDate> days = curve.days().stream().map(PriceDay::day);
        return Stream.concat(days, forecastToo ? curve.forecast().stream().map(ForecastPoint::day) : Stream.empty())
                .min(Comparator.comparingDouble(day -> Math.abs(PricePlot.time(day) - time))).orElse(null);
    }

    static List<ChartHover.Row> rows(PriceCurve curve, Set<PriceLayer> shown, LocalDate day) {
        List<ChartHover.Row> rows = new ArrayList<>();
        curve.days().stream().filter(traded -> traded.day().equals(day)).findFirst().ifPresent(traded -> {
            rows.add(new ChartHover.Row(PriceLayer.PRICE.toString(), price(traded.average()),
                    shown.contains(PriceLayer.PRICE) ? PriceLayer.PRICE.color() : null));
            addAverage(rows, PriceLayer.SHORT_AVERAGE, curve.shortAverage(), shown, day);
            addAverage(rows, PriceLayer.LONG_AVERAGE, curve.longAverage(), shown, day);
            var range = shown.contains(PriceLayer.RANGE) ? PriceLayer.RANGE.color() : null;
            rows.add(new ChartHover.Row("Highest", price(traded.highest()), range));
            rows.add(new ChartHover.Row("Lowest", price(traded.lowest()), range));
            rows.add(new ChartHover.Row("Sold", Text.count(traded.volume()),
                    shown.contains(PriceLayer.VOLUME) ? PriceLayer.VOLUME.color() : null));
            rows.add(new ChartHover.Row("Orders", Text.count(traded.orders()), null));
        });
        if (rows.isEmpty()) {
            curve.forecast().stream().filter(guess -> guess.day().equals(day)).findFirst().ifPresent(guess -> {
                rows.add(new ChartHover.Row(PriceLayer.FORECAST.toString(), price(guess.value()),
                        PriceLayer.FORECAST.color()));
                rows.add(new ChartHover.Row("Likely between", price(guess.low()) + " and " + price(guess.high()),
                        null));
            });
        }
        return rows;
    }

    private static void addAverage(List<ChartHover.Row> rows, PriceLayer layer, List<Point> average,
                                   Set<PriceLayer> shown, LocalDate day) {
        if (shown.contains(layer)) {
            average.stream().filter(point -> point.day().equals(day)).findFirst().ifPresent(point ->
                    rows.add(new ChartHover.Row(layer.toString(), price(point.value()), layer.color())));
        }
    }

    private static String price(double value) {
        return IskFormatter.formatPlain(value);
    }

    private final class Hover extends AbstractOverlay implements Overlay {

        private LocalDate day;
        private int mouseY;

        void show(LocalDate newDay, int newMouseY) {
            if (newDay == null ? day != null : !newDay.equals(day) || newMouseY != mouseY) {
                day = newDay;
                mouseY = newMouseY;
                fireOverlayChanged();
            }
        }

        void clear() {
            show(null, 0);
        }

        @Override
        public void paintOverlay(Graphics2D g2, ChartPanel chartPanel) {
            Rectangle2D area = chartPanel.getScreenDataArea();
            if (day == null || area == null || area.isEmpty()) {
                return;
            }
            double x = plot.x(day, area);
            if (x < area.getMinX() - 1 || x > area.getMaxX() + 1) {
                return;
            }
            Graphics2D g = (Graphics2D) g2.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Shape clip = g.getClip();
            g.clip(area);
            ChartHover.paintLine(g, area, x);
            PriceCurve curve = plot.curve();
            boolean guessed = curve.days().stream().noneMatch(traded -> traded.day().equals(day));
            if (guessed) {
                curve.forecast().stream().filter(guess -> guess.day().equals(day)).forEach(guess ->
                        dot(g, area, x, PriceLayer.FORECAST, guess.value()));
            } else {
                curve.longAverage().stream().filter(point -> point.day().equals(day)).forEach(point ->
                        dot(g, area, x, PriceLayer.LONG_AVERAGE, point.value()));
                curve.shortAverage().stream().filter(point -> point.day().equals(day)).forEach(point ->
                        dot(g, area, x, PriceLayer.SHORT_AVERAGE, point.value()));
                curve.days().stream().filter(traded -> traded.day().equals(day)).forEach(traded ->
                        dot(g, area, x, PriceLayer.PRICE, traded.average()));
            }
            g.setClip(clip);
            ChartHover.paintBox(g, area, x, mouseY, DAY.format(day) + (guessed ? " (a guess)" : ""),
                    rows(curve, shown(), day), chartPanel.getBackground());
            g.dispose();
        }

        private void dot(Graphics2D g, Rectangle2D area, double x, PriceLayer layer, double price) {
            if (plot.isShown(layer)) {
                ChartHover.paintDot(g, x, plot.y(price, area), layer.color(), view.getBackground());
            }
        }
    }

    private record Key(PriceLayer layer) implements Icon {

        private static final int WIDTH = 18;
        private static final int HEIGHT = 12;
        private static final int[] BARS = {5, 9, 7, 12};

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            FlatUIUtils.setRenderingHints(g);
            g.setColor(layer.color());
            switch (layer) {
                case RANGE -> g.fill(new Rectangle2D.Double(x, y + 1.0, WIDTH, HEIGHT - 2.0));
                case VOLUME -> {
                    for (int i = 0; i < BARS.length; i++) {
                        g.fill(new Rectangle2D.Double(x + i * 5.0, y + HEIGHT - BARS[i], 3, BARS[i]));
                    }
                }
                case FORECAST -> line(g, x, y, new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0f,
                        new float[]{1f, 5f}, 0f));
                default -> line(g, x, y, new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            }
            g.dispose();
        }

        private static void line(Graphics2D g, int x, int y, BasicStroke stroke) {
            g.setStroke(stroke);
            g.draw(new Line2D.Double(x + 1.5, y + HEIGHT / 2.0, x + WIDTH - 1.5, y + HEIGHT / 2.0));
        }

        @Override
        public int getIconWidth() {
            return WIDTH;
        }

        @Override
        public int getIconHeight() {
            return HEIGHT;
        }
    }
}
