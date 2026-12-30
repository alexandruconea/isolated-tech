package com.evefarm.ui;

import com.evefarm.model.LpGain;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarMapFixture;
import com.evefarm.model.TrackerSnapshot;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.LpProduction;
import com.evefarm.service.PlanetScheme;
import com.evefarm.service.StarMapLiveService.Live;
import com.evefarm.service.StarMapService.MyData;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.ScaledLook;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.axis.DateTickUnit;
import org.jfree.chart.axis.DateTickUnitType;
import org.jfree.chart.axis.NumberTickUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import javax.swing.JComponent;
import javax.swing.JLabel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.evefarm.ui.scale.ScaledLook.scale;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(ScaledLook.class)
class LargerPartsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 12);

    private static Arguments part(String what, Dimension size, Callable<JComponent> made) {
        return arguments(what, size, made);
    }

    static Stream<Arguments> partsDrawnByHand() {
        return Stream.of(
                part("the squares of a level", null, LargerPartsTest::levels),
                part("the days of a year", null, LargerPartsTest::year),
                part("a share", null, LargerPartsTest::share),
                part("a trend", null, () -> new JLabel(new Sparkline(List.of(1.0, 4.0, 2.0, 5.0)))),
                part("a pin", null, () -> new JLabel(new PinMark(Color.RED, Color.WHITE))),
                part("a line with a picture", null, () -> new TileLine(Swatch.dot(Color.RED), " ", " ")),
                part("what a product is made from", new Dimension(1200, 700), LargerPartsTest::diagram),
                part("a chart", new Dimension(700, 400), LargerPartsTest::chart),
                part("the map", new Dimension(700, 400), LargerPartsTest::map));
    }

    private static LevelPicker levels() {
        LevelPicker picker = new LevelPicker(5, level -> {
        });
        picker.show(3, 5);
        return picker;
    }

    private static ShareBar share() {
        ShareBar bar = new ShareBar(0.4, () -> Color.RED);
        bar.setForeground(Color.WHITE);
        return bar;
    }

    private static LpHeatmap year() {
        LpHeatmap heatmap = new LpHeatmap(DayOfWeek.MONDAY);
        heatmap.setData(LpProduction.byDay(IntStream.range(0, 90).mapToObj(day -> new LpGain(1, "Aurelia Vex",
                1_000_035, "Caldari Navy", 1_000L * (day % 7), TODAY.minusDays(day).atTime(12, 0)
                .toInstant(ZoneOffset.UTC), null)).toList(), ZoneOffset.UTC), TODAY.minusDays(90), TODAY);
        heatmap.select(TODAY.minusDays(30));
        return heatmap;
    }

    private static ItemIconService icons() {
        ItemIconService icons = mock(ItemIconService.class);
        when(icons.liveImage(any(), anyInt())).thenReturn(Swatch.dot(Color.RED));
        return icons;
    }

    private static PlanetDiagram diagram() {
        PlanetDiagram diagram = new PlanetDiagram(icons(), mock(PlanetDiagram.Listener.class));
        diagram.show(new PlanetScheme(SavedPlanets.CHAINS), SavedPlanets.CHAINS, null);
        return diagram;
    }

    private static ChartView chart() {
        DateAxis days = new DateAxis();
        days.setTickUnit(new DateTickUnit(DateTickUnitType.DAY, 1));
        IskAxis values = new IskAxis();
        values.setTickUnit(new NumberTickUnit(10));
        TrackerPlot plot = new TrackerPlot(days, values);
        ChartView view = new ChartView(new JFreeChart(null, JFreeChart.DEFAULT_TITLE_FONT, plot, false),
                new Dimension(700, 400));
        plot.setDataset(new TrackerChartFactory().buildDataset(IntStream.range(0, 5).mapToObj(day ->
                TrackerSnapshot.of(1, Instant.parse("2026-12-01T12:00:00Z").plusSeconds(86_400L * day),
                        60 + 20 * (day % 3), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)).toList(), Set.of("Wallet Balance")));
        ChartStyle.current("Panel.background").apply(view.getChart(), plot);
        return view;
    }

    private static StarMapView map() {
        StarMap map = StarMapFixture.newEden();
        StarMapView view = new StarMapView(system -> List.of(), way -> null, mock(StarMapView.Listener.class));
        view.show(StarMapLook.of(StarMapLayer.SECURITY, map, Live.NONE, MyData.NONE,
                StarMapColors.ofTheme()), map);
        return view;
    }

    private static BufferedImage picture(JComponent part, Dimension size, int times) {
        return inTheWindow(() -> {
            Dimension shown = size == null ? part.getPreferredSize()
                    : new Dimension(size.width * times, size.height * times);
            BufferedImage picture = ThemeLook.picture(part, shown.width, shown.height);
            return part instanceof LpHeatmap year ? squares(year, picture) : picture;
        });
    }

    // without the letters around them, which are not exactly twice as wide in a font twice as large
    private static BufferedImage squares(LpHeatmap year, BufferedImage picture) {
        int middle = picture.getWidth() / 2;
        int[] down = IntStream.range(0, picture.getHeight()).filter(y -> IntStream.range(0, Scale.px(5))
                .anyMatch(beside -> year.dateAt(new Point(middle + beside, y)) != null)).toArray();
        int left = IntStream.range(0, middle).filter(x -> year.dateAt(new Point(x, down[0])) != null)
                .findFirst().orElseThrow();
        return picture.getSubimage(left, down[0], picture.getWidth() - left, down[down.length - 1] + 1 - down[0]);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("partsDrawnByHand")
    void whatIsDrawnByHandLooksTheSameWhenItIsLarger(String what, Dimension size, Callable<JComponent> made) {
        JComponent part = inTheWindow(() -> Scale.drawnElsewhere(made.call()));
        BufferedImage usual = picture(part, size, 1);

        scale(200);
        BufferedImage larger = picture(part, size, 2);
        // a line of text is not exactly twice as high in a font twice as large
        boolean text = part instanceof TileLine;
        assertEquals(2.0 * usual.getWidth(), larger.getWidth(), text ? 2 : 0);
        assertEquals(2.0 * usual.getHeight(), larger.getHeight(), text ? 6 : 0);
        assertEquals(0, apart(usual, larger), 0.15);

        scale(100);
        assertEquals(0, missing(usual, picture(part, size, 1)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("partsDrawnByHand")
    void inAsMuchRoomAsBeforeItIsDrawnLikeOneMadeAtThatScale(String what, Dimension size, Callable<JComponent> made) {
        JComponent part = inTheWindow(() -> Scale.drawnElsewhere(made.call()));
        Dimension room = new Dimension(700, 400);
        BufferedImage usual = picture(part, room, 1);

        scale(150);
        BufferedImage larger = picture(part, room, 1);
        assertFalse(same(usual, larger));
        assertTrue(same(picture(inTheWindow(made), room, 1), larger));
    }

    @Test
    @ExtendWith(NewEdenLook.class)
    void theGroundBehindAChartIsAlsoDrawnAgain() {
        ChartView chart = inTheWindow(() -> Scale.drawnElsewhere(chart()));
        Dimension room = new Dimension(700, 400);
        picture(chart, room, 1);

        scale(200);
        assertTrue(same(picture(inTheWindow(LargerPartsTest::chart), room, 1), picture(chart, room, 1)));
    }

    private static boolean same(BufferedImage one, BufferedImage other) {
        return Arrays.equals(one.getRGB(0, 0, one.getWidth(), one.getHeight(), null, 0, one.getWidth()),
                other.getRGB(0, 0, other.getWidth(), other.getHeight(), null, 0, other.getWidth()));
    }

    // letters are not exactly twice as wide, so what stands after them can begin at an odd point
    private static double apart(BufferedImage usual, BufferedImage larger) {
        return IntStream.range(0, 4).mapToObj(from -> half(larger, from % 2, from / 2))
                .mapToDouble(half -> Math.max(missing(usual, half), missing(half, usual))).min().orElseThrow();
    }

    private static BufferedImage half(BufferedImage picture, int left, int top) {
        BufferedImage half = new BufferedImage((picture.getWidth() - left) / 2, (picture.getHeight() - top) / 2,
                BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < half.getHeight(); y++) {
            for (int x = 0; x < half.getWidth(); x++) {
                int[] four = picture.getRGB(left + 2 * x, top + 2 * y, 2, 2, null, 0, 2);
                half.setRGB(x, y, average(four, 16) << 16 | average(four, 8) << 8 | average(four, 0));
            }
        }
        return half;
    }

    private static int average(int[] pixels, int shift) {
        return IntStream.of(pixels).map(pixel -> pixel >> shift & 0xFF).sum() / pixels.length;
    }

    // of the points that are not ground, the share without one like it at the same place or beside it
    private static double missing(BufferedImage drawn, BufferedImage other) {
        int[] all = drawn.getRGB(0, 0, drawn.getWidth(), drawn.getHeight(), null, 0, drawn.getWidth());
        int ground = IntStream.of(all).boxed().collect(Collectors.groupingBy(Function.identity(),
                Collectors.counting())).entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
        int ink = 0;
        int missing = 0;
        for (int y = 1; y < Math.min(drawn.getHeight(), other.getHeight()) - 1; y++) {
            for (int x = 1; x < Math.min(drawn.getWidth(), other.getWidth()) - 1; x++) {
                int point = drawn.getRGB(x, y);
                if (!alike(point, ground)) {
                    ink++;
                    int[] around = other.getRGB(x - 1, y - 1, 3, 3, null, 0, 3);
                    missing += IntStream.of(around).anyMatch(near -> alike(point, near)) ? 0 : 1;
                }
            }
        }
        assertTrue(ink > 0, "nothing is drawn");
        return (double) missing / ink;
    }

    private static boolean alike(int one, int other) {
        return IntStream.of(16, 8, 0).allMatch(shift -> Math.abs((one >> shift & 0xFF) - (other >> shift & 0xFF)) < 48);
    }
}
