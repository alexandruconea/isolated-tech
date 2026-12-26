package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.PriceDay;
import com.evefarm.service.PriceCurve;
import org.junit.jupiter.api.Test;

import javax.swing.JCheckBox;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceChartTest {

    private static final LocalDate FIRST = LocalDate.of(2026, 10, 1);
    private static final Set<PriceLayer> EVERYTHING = EnumSet.allOf(PriceLayer.class);
    private static final PriceCurve CURVE = PriceCurve.of(IntStream.range(0, 60)
            .mapToObj(i -> new PriceDay(FIRST.plusDays(i), 100 + i, 110 + i, 90 + i, 1_000 + i, 12)).toList(), false);

    private final Database database = new Database(":memory:");
    private final SettingsDao settings;

    PriceChartTest() {
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
    }

    private static <T extends Component> List<T> all(Container parent, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component child : parent.getComponents()) {
            if (type.isInstance(child)) {
                found.add(type.cast(child));
            }
            if (child instanceof Container container) {
                found.addAll(all(container, type));
            }
        }
        return found;
    }

    private static JCheckBox box(PriceChart chart, PriceLayer layer) {
        return all(chart, JCheckBox.class).stream().filter(box -> layer.toString().equals(box.getText())).findFirst()
                .orElseThrow();
    }

    @Test
    void theForecastIsHiddenUntilItIsAskedFor() {
        assertEquals(Set.of(PriceLayer.FORECAST), PriceChart.hidden(""));
        assertEquals(Set.of(), PriceChart.hidden("none"));
        assertEquals(Set.of(PriceLayer.RANGE, PriceLayer.VOLUME), PriceChart.hidden("RANGE,VOLUME,GONE"));
    }

    @Test
    void theChosenLinesAreRemembered() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            PriceChart chart = new PriceChart(settings, () -> {
            });
            assertTrue(box(chart, PriceLayer.RANGE).isSelected());
            box(chart, PriceLayer.FORECAST).doClick();
            assertEquals("none", settings.getOrDefault(SettingsDao.PRICE_HISTORY_HIDDEN, ""));
            box(chart, PriceLayer.RANGE).doClick();

            PriceChart next = new PriceChart(settings, () -> {
            });
            assertTrue(box(next, PriceLayer.FORECAST).isSelected());
            assertTrue(!box(next, PriceLayer.RANGE).isSelected());
        });
    }

    @Test
    void theDayUnderTheMouseIsTheNearestOne() {
        double noon = PricePlot.time(FIRST.plusDays(3)) + PricePlot.DAY / 3;
        assertEquals(FIRST.plusDays(3), PriceChart.nearest(CURVE, false, noon));
        double later = PricePlot.time(FIRST.plusDays(62));
        assertEquals(FIRST.plusDays(59), PriceChart.nearest(CURVE, false, later));
        assertEquals(FIRST.plusDays(62), PriceChart.nearest(CURVE, true, later), "a day of the forecast");
        assertNull(PriceChart.nearest(PriceCurve.NONE, true, noon));
    }

    @Test
    void pointingAtADayTellsEverythingAboutIt() {
        List<ChartHover.Row> rows = PriceChart.rows(CURVE, EVERYTHING, FIRST.plusDays(40));

        assertEquals(List.of("Average price", "5-day average", "20-day average", "Highest", "Lowest", "Sold", "Orders"),
                rows.stream().map(ChartHover.Row::name).toList());
        assertEquals(List.of("140.00", "138.00", "130.50", "150.00", "130.00", "1,040", "12"),
                rows.stream().map(ChartHover.Row::value).toList());
        assertEquals(PriceLayer.PRICE.color(), rows.getFirst().color());
    }

    @Test
    void linesThatAreNotDrawnHaveNoColorNorAverage() {
        List<ChartHover.Row> rows = PriceChart.rows(CURVE, Set.of(PriceLayer.LONG_AVERAGE), FIRST.plusDays(40));

        assertEquals(List.of("Average price", "20-day average", "Highest", "Lowest", "Sold", "Orders"),
                rows.stream().map(ChartHover.Row::name).toList());
        assertNull(rows.getFirst().color());
        assertEquals(List.of("Average price", "Highest", "Lowest", "Sold", "Orders"),
                PriceChart.rows(CURVE, EVERYTHING, FIRST).stream().map(ChartHover.Row::name).toList(),
                "the averages start later");
    }

    @Test
    void aDayOfTheForecastIsAGuess() {
        List<ChartHover.Row> rows = PriceChart.rows(CURVE, EVERYTHING, FIRST.plusDays(60));

        assertEquals("Forecast", rows.getFirst().name());
        assertEquals("159.75", rows.getFirst().value());
        assertEquals("159.75 and 159.75", rows.get(1).value());
        assertEquals(List.of(), PriceChart.rows(CURVE, EVERYTHING, FIRST.plusDays(90)));
    }

    @Test
    void aPeriodIsCountedBackFromTheLastTrade() {
        assertEquals(15, PricePeriod.TWO_WEEKS.of(CURVE.days()).size());
        assertEquals(60, PricePeriod.ALL.of(CURVE.days()).size());
        assertEquals(60, PricePeriod.YEAR.of(CURVE.days()).size());
        assertEquals(List.of(), PricePeriod.TWO_WEEKS.of(List.of()));
        assertEquals("in 2 weeks", PricePeriod.TWO_WEEKS.inWords());
        assertEquals("in all its days", PricePeriod.ALL.inWords());
    }

    private static Color at(BufferedImage picture, double x, double y) {
        return new Color(picture.getRGB((int) Math.round(x), (int) Math.round(y)));
    }

    @Test
    void theVolumeHasItsOwnStripUnderThePrices() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            PriceChart chart = new PriceChart(settings, () -> {
            });
            chart.setSize(700, 420);
            chart.doLayout();
            chart.show(CURVE, PricePeriod.ALL);
            ChartView view = all(chart, ChartView.class).getFirst();
            PricePlot plot = (PricePlot) view.getChart().getPlot();
            BufferedImage picture = new BufferedImage(view.getWidth(), view.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = picture.createGraphics();
            view.paint(g);
            g.dispose();
            Rectangle2D area = view.getScreenDataArea();

            double strip = area.getMaxY() - area.getHeight() * 0.15;
            for (PriceDay day : CURVE.days()) {
                assertTrue(plot.y(day.lowest(), area) < strip, "the lowest price of " + day.day());
            }
            double x = plot.x(FIRST.plusDays(30), area);
            assertEquals(PriceLayer.VOLUME.color(), at(picture, x, area.getMaxY() - 4));
        });
    }

    @Test
    void withoutTheVolumeThePricesGetTheWholeHeight() {
        PricePlot plot = new PricePlot();
        Rectangle2D area = new Rectangle2D.Double(0, 0, 600, 400);
        plot.show(CURVE, Set.of(PriceLayer.PRICE, PriceLayer.VOLUME));
        plot.getRangeAxis().setRange(100, 200);
        assertEquals(320, plot.y(100, area), 1e-6);
        assertEquals(100, plot.getRangeAxis().java2DToValue(320, area, plot.getRangeAxisEdge()), 1e-6);

        plot.show(CURVE, Set.of(PriceLayer.PRICE));
        plot.getRangeAxis().setRange(100, 200);
        assertEquals(400, plot.y(100, area), 1e-6);
    }

    @Test
    void theScaleFollowsTheLinesInSight() {
        PricePlot plot = new PricePlot();
        plot.show(CURVE, Set.of(PriceLayer.PRICE));
        assertEquals(1, plot.getDataset().getSeriesCount());
        plot.show(CURVE, Set.of(PriceLayer.PRICE, PriceLayer.RANGE, PriceLayer.FORECAST));
        assertEquals(5, plot.getDataset().getSeriesCount());
        plot.show(CURVE, Set.of(PriceLayer.VOLUME));
        assertEquals(1, plot.getDataset().getSeriesCount(), "the prices still scale the axis");
        plot.show(CURVE, Set.of());
        assertEquals(0, plot.getDataset().getSeriesCount());
        plot.show(PriceCurve.NONE, EVERYTHING);
        assertEquals(0, plot.getDataset().getSeriesCount());
    }
}
