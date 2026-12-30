package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.PriceDay;
import com.evefarm.service.PriceCurve;
import com.evefarm.service.PriceHistoryService;
import com.evefarm.service.PriceHistoryService.Histories;
import com.evefarm.service.PriceTrend;
import com.evefarm.service.TableServices;
import com.evefarm.ui.Figures.Figure;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.column.Change;
import com.evefarm.ui.column.ColumnCopySupport;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Gaps;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.util.IskFormatter;
import com.evefarm.util.Text;
import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.ButtonGroup;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JToggleButton;
import java.awt.BorderLayout;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

final class PriceHistoryView extends JPanel {

    @FunctionalInterface
    interface Quotes {

        Quotes NONE = (typeId, region, maxAge) -> null;

        MarketQuote read(int typeId, MarketPlace region, Duration maxAge);
    }

    private static final Duration MAX_AGE = Duration.ofMinutes(30);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US);

    private final transient PriceHistoryService priceHistoryService;
    private final transient Quotes quotes;
    private final transient SettingsDao settings;
    private final Figures figures = new Figures();
    private final PriceChart chart;
    private final PriceDaysTableModel days = new PriceDaysTableModel();
    private final JTable daysTable = new JTable();
    private final transient EmptyHint daysHint;
    private final JCheckBox outliersBox = new JCheckBox("Hide outliers", true);
    private final Map<PricePeriod, JToggleButton> periodButtons = new EnumMap<>(PricePeriod.class);
    private final ButtonGroup periodGroup = new ButtonGroup();
    private final AtomicInteger generation = new AtomicInteger();
    private PricePeriod period;
    private transient Asked asked;
    private transient List<PriceDay> history = List.of();
    private transient MarketQuote quote;

    private record Asked(int typeId, String name, MarketPlace region) {
    }

    private record Read(Histories histories, MarketQuote quote) {
    }

    PriceHistoryView(TableServices tableServices, SettingsDao settings, PriceHistoryService priceHistoryService,
                     Quotes quotes) {
        super(Layouts.border(0, 6));
        this.priceHistoryService = priceHistoryService;
        this.quotes = quotes;
        this.settings = settings;
        this.period = settings.getEnum(SettingsDao.PRICE_HISTORY_PERIOD, PricePeriod.class)
                .orElse(PricePeriod.THREE_MONTHS);
        this.chart = new PriceChart(settings, periodGroup::clearSelection);
        SortableTables.withColumnChooser(daysTable, days, "priceDays", tableServices.columns());
        ColumnCopySupport.install(daysTable, days);
        daysHint = EmptyHint.in(daysTable);
        outliersBox.setToolTipText("Leave out the days and the prices far from the others around them, such as a "
                + "single one sold for a hundred times its price");
        outliersBox.addActionListener(e -> showHistory(true));
        buildUi();
    }

    private void buildUi() {
        JPanel controls = new JPanel(new WrapFlowLayout(2, 2));
        controls.setBorder(Borders.empty(0, 8, 0, 0));
        for (PricePeriod choice : PricePeriod.values()) {
            JToggleButton button = new JToggleButton(choice.toString());
            button.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
            button.addActionListener(e -> choose(choice));
            periodButtons.put(choice, button);
            periodGroup.add(button);
            controls.add(button);
        }
        periodButtons.get(period).setSelected(true);
        controls.add(Gaps.across(6));
        controls.add(outliersBox);
        JPanel top = new JPanel(Layouts.border(0, 4));
        top.add(figures, BorderLayout.CENTER);
        top.add(controls, BorderLayout.SOUTH);
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Chart", chart);
        tabs.addTab("Day by day", new JScrollPane(daysTable));
        add(top, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
    }

    void setCompact(boolean compact) {
        figures.setCompact(compact);
    }

    void clear(String reason) {
        generation.incrementAndGet();
        asked = null;
        history = List.of();
        quote = null;
        say(reason);
        showHistory(false);
    }

    void show(int typeId, String name, MarketPlace region, boolean again) {
        Asked wanted = new Asked(typeId, name, region);
        boolean same = wanted.equals(asked);
        asked = wanted;
        if (same && !again) {
            return;
        }
        int current = generation.incrementAndGet();
        say("Reading its prices in " + region.name() + "...");
        BackgroundLoader.load(current, generation, () -> priceHistoryService.saved(region.id(), List.of(typeId),
                LocalDate.EPOCH), saved -> {
            if (!same) {
                quote = null;
                history = saved.of(typeId);
                showHistory(false);
            }
            readNew(current, again);
        }, "the saved prices of " + name);
    }

    private void readNew(int current, boolean again) {
        Asked wanted = asked;
        MarketPlace in = wanted.region();
        BackgroundLoader.load(current, generation, () -> new Read(priceHistoryService.read(in.id(),
                List.of(wanted.typeId()), LocalDate.EPOCH, (done, total) -> {
                }), quotes.read(wanted.typeId(), in, again ? Duration.ZERO : MAX_AGE)), read -> {
            boolean first = history.isEmpty();
            history = read.histories().of(wanted.typeId());
            quote = read.quote();
            say(read.histories().unread().isEmpty() ? "It wasn't sold in " + in.name() + " in the last year."
                    : "Couldn't read its prices - see the log.");
            showHistory(!first);
        }, "the prices of " + wanted.name(), failure -> say("Couldn't read its prices - see the log."));
    }

    private void say(String text) {
        chart.say(text);
        daysHint.say(text);
    }

    private void choose(PricePeriod chosen) {
        period = chosen;
        settings.set(SettingsDao.PRICE_HISTORY_PERIOD, chosen.name());
        chart.glideTo(chosen);
        showNumbers(curve());
    }

    private PriceCurve curve() {
        return PriceCurve.of(history, outliersBox.isSelected());
    }

    private void showHistory(boolean keepPlace) {
        PriceCurve curve = curve();
        if (keepPlace) {
            chart.refresh(curve);
        } else {
            periodButtons.get(period).setSelected(true);
            chart.show(curve, period);
        }
        showNumbers(curve);
    }

    private void showNumbers(PriceCurve curve) {
        figures.show(asked == null ? List.of() : figures(curve.days(), quote, period, asked.region()));
        days.setRows(PriceDaysTableModel.newestFirst(period.of(curve.days())));
        TableStyler.packColumns(daysTable);
    }

    static List<Figure> figures(List<PriceDay> days, MarketQuote quote, PricePeriod period, MarketPlace region) {
        List<Figure> figures = new ArrayList<>();
        if (!days.isEmpty()) {
            PriceDay last = days.getLast();
            figures.add(new Figure("Average price", IskFormatter.formatPlain(last.average()) + " ISK",
                    "on " + DAY.format(last.day()), "What was paid on average on the last day it was traded in "
                    + region.name()));
            figures.add(change("In 7 days", days, 7));
            figures.add(change("In 30 days", days, 30));
            List<PriceDay> shown = period.of(days);
            figures.add(new Figure("Lowest and highest",
                    compact(shown.stream().mapToDouble(PriceDay::average).min().orElse(0)) + " - "
                            + compact(shown.stream().mapToDouble(PriceDay::average).max().orElse(0)),
                    period.inWords(), "The lowest and the highest daily average"));
            double perDay = PriceTrend.since(days, last.day().minusDays(29)).stream().mapToDouble(PriceDay::volume)
                    .sum() / 30;
            figures.add(new Figure("Sold a day", compact(perDay), compact(perDay * last.average()) + " ISK",
                    "About how many are sold in " + region.name() + " each day, over the last 30 days, and what is "
                            + "paid for them"));
        }
        if (quote != null && quote.sellMin() != null) {
            figures.add(new Figure("Lowest sell order", IskFormatter.formatPlain(quote.sellMin()) + " ISK",
                    orders(quote.sellOrders()), "The cheapest one listed for sale now in " + region.name()));
        }
        if (quote != null && quote.buyMax() != null) {
            figures.add(new Figure("Highest buy order", IskFormatter.formatPlain(quote.buyMax()) + " ISK",
                    quote.sellMin() == null ? orders(quote.buyOrders()) : spread(quote.buyMax() / quote.sellMin() - 1),
                    "The most a buy order offers now in " + region.name() + ", and how far it is from the lowest "
                            + "sell order. The two can be in different stations"));
        }
        return figures;
    }

    private static Figure change(String label, List<PriceDay> days, int length) {
        Double share = PriceTrend.change(days, length);
        Change change = new Change(share);
        double before = share == null ? 0 : days.getLast().average() / (1 + share);
        return new Figure(label, share == null ? "-" : change.toString(),
                share == null ? "no price then" : "from " + IskFormatter.formatPlain(before),
                "How much the average price moved in " + length + " days", TableStyler.colorOf(change, null));
    }

    private static String spread(double share) {
        return String.format(Locale.US, "%.1f%% %s", Math.abs(share) * 100, share > 0 ? "higher" : "lower");
    }

    private static String orders(int orders) {
        return Text.count(orders, "order");
    }

    private static String compact(double value) {
        return new CompactIskNumberFormat(2).format(value);
    }
}
