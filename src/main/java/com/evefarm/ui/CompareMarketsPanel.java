package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.service.MarketComparison;
import com.evefarm.service.MarketComparison.Row;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.PriceGroup;
import com.evefarm.service.PriceListService;
import com.evefarm.service.PriceListService.Item;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.util.DateUtil;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

final class CompareMarketsPanel extends TabPanel {

    private static final Duration MAX_AGE = Duration.ofMinutes(30);

    private final AppContext appContext;
    private final SettingsDao settings;
    private final IntConsumer openHistory;
    private final JComboBox<PriceGroup> groupCombo = new JComboBox<>(PriceGroup.values());
    private final JComboBox<MarketPrice> priceCombo = new JComboBox<>(MarketPrice.values());
    private final MarketChips chips;
    private final JLabel status = new ClippedLabel();
    private final AtomicInteger generation = new AtomicInteger();
    private Comparison comparison;
    private volatile Loaded loaded = new Loaded(List.of(), List.of(), 0);

    private record Loaded(List<Item> items, List<Prices> markets, double salesTax) {
    }

    CompareMarketsPanel(AppContext appContext, IntConsumer openHistory) {
        super(new BorderLayout());
        this.appContext = appContext;
        this.settings = appContext.settingsDao;
        this.openHistory = openHistory;
        chips = new MarketChips(settings, this::marketsChanged);
        groupCombo.setSelectedItem(settings.getEnum(SettingsDao.COMPARE_GROUP, PriceGroup.class)
                .orElse(PriceGroup.MINERALS));
        priceCombo.setSelectedItem(settings.getEnum(SettingsDao.COMPARE_PRICE, MarketPrice.class)
                .orElse(MarketPrice.SELL_MIN));
        buildUi();
        compare();
    }

    private void buildUi() {
        ComboSizing.options(groupCombo);
        groupCombo.setToolTipText("What to compare. Your list is the one from Price History");
        groupCombo.addActionListener(e -> {
            settings.set(SettingsDao.COMPARE_GROUP, group().name());
            load(false);
        });
        ComboSizing.options(priceCombo);
        priceCombo.setToolTipText("The price to compare. Traded Average is what was really paid in the region over the "
                + "last 7 days, the others come from the orders listed now");
        priceCombo.addActionListener(e -> {
            settings.set(SettingsDao.COMPARE_PRICE, price().name());
            load(false);
        });
        JButton refreshButton = new JButton("Refresh Prices", Icons.REFRESH);
        refreshButton.setToolTipText("Read today's prices again. They are read by themselves every 30 minutes");
        refreshButton.addActionListener(e -> load(true));

        JPanel controls = new JPanel(new WrapFlowLayout(0, 4));
        controls.add(OreTermsBar.part("Show", groupCombo));
        controls.add(OreTermsBar.part("Price", priceCombo));
        JPanel actions = new JPanel(Layouts.flow(FlowLayout.RIGHT, 8, 4));
        actions.add(refreshButton);
        JPanel top = new JPanel(new BorderLayout());
        top.add(controls, BorderLayout.CENTER);
        top.add(actions, BorderLayout.EAST);
        status.setForeground(UiColors.muted());
        status.setBorder(Borders.empty(2, 6, 0, 0));
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBorder(Borders.empty(4, 6, 4, 12));
        bar.add(top, BorderLayout.NORTH);
        bar.add(chips, BorderLayout.CENTER);
        bar.add(status, BorderLayout.SOUTH);
        add(bar, BorderLayout.NORTH);
    }

    @Override
    void onFirstShown() {
        onShown();
    }

    @Override
    void onShown() {
        load(false);
    }

    private PriceGroup group() {
        return (PriceGroup) groupCombo.getSelectedItem();
    }

    private MarketPrice price() {
        return (MarketPrice) priceCombo.getSelectedItem();
    }

    private void marketsChanged() {
        loaded = new Loaded(List.of(), List.of(), 0);
        compare();
        load(false);
    }

    private void compare() {
        if (comparison != null) {
            remove(comparison);
        }
        List<MarketPlace> markets = chips.markets();
        int against = markets.indexOf(chips.against());
        comparison = new Comparison(appContext, markets, against, () -> rows(against), openHistory);
        add(comparison, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private List<Row> rows(int against) {
        Loaded from = loaded;
        return from.markets().isEmpty() ? List.of()
                : MarketComparison.rows(from.items(), from.markets(), against, price(), from.salesTax());
    }

    private void load(boolean again) {
        int current = generation.incrementAndGet();
        List<MarketPlace> markets = chips.markets();
        PriceGroup group = group();
        boolean trades = price() == MarketPrice.TRADED;
        status.setText("Reading the prices of " + markets.stream().map(MarketPlace::name)
                .collect(Collectors.joining(", ")) + "...");
        BackgroundLoader.load(current, generation, () -> read(markets, group, again), first -> {
            show(first, group);
            if (trades && first.markets().stream().anyMatch(prices -> prices.untraded() > 0)) {
                readTrades(current, first, group);
            } else {
                status.setText(status(first.markets(), trades));
            }
        }, "the prices to compare", failure -> status.setText("Couldn't read the items - see the log."));
    }

    private Loaded read(List<MarketPlace> markets, PriceGroup group, boolean again) {
        PriceListService lists = appContext.priceListService;
        List<Item> items = lists.items(group, lists.catalog(group));
        return new Loaded(items, appContext.marketPriceService.prices(markets,
                items.stream().map(Item::typeId).toList(), again ? Duration.ZERO : MAX_AGE),
                appContext.sellingFeesService.sellerFees().salesTax());
    }

    private void readTrades(int current, Loaded first, PriceGroup group) {
        BackgroundLoader.load(current, generation, () -> new Loaded(first.items(), first.markets().stream()
                .map(prices -> appContext.marketPriceService.withTrades(prices, (done, total) -> {
                    if (done % 10 == 0) {
                        SwingUtilities.invokeLater(() -> {
                            if (current == generation.get()) {
                                status.setText("Reading what was traded in " + prices.place().name() + ": " + done
                                        + " of " + total);
                            }
                        });
                    }
                })).toList(), first.salesTax()), complete -> {
            generation.incrementAndGet();
            show(complete, group);
            status.setText(status(complete.markets(), true));
        }, "what was traded", failure -> status.setText("Couldn't read what was traded - see the log."));
    }

    private void show(Loaded newlyLoaded, PriceGroup group) {
        loaded = newlyLoaded;
        comparison.reload(!newlyLoaded.items().isEmpty() ? "None of these markets has a price for them."
                : group == PriceGroup.YOURS ? "Your list is empty. Add items to it in Price History."
                : "The items couldn't be read from EVE's data - see the log.");
    }

    static String status(List<Prices> markets, boolean trades) {
        List<String> unread = markets.stream().filter(prices -> prices.outdated() || prices.readAt() == null
                || trades && prices.untraded() > 0).map(prices -> prices.place().name()).toList();
        Instant oldest = markets.stream().map(Prices::readAt).filter(Objects::nonNull)
                .min(Comparator.naturalOrder()).orElse(null);
        String status = oldest == null ? "No prices could be read - see the log."
                : "Prices from " + DateUtil.format(oldest) + ".";
        return unread.isEmpty() || oldest == null ? status
                : status + " Couldn't read all of " + String.join(", ", unread) + " - see the log.";
    }

    private static final class Comparison extends JPanel {

        private final transient DataTablePanelSupport<Row> support;

        Comparison(AppContext appContext, List<MarketPlace> markets, int against, Supplier<List<Row>> rows,
                   IntConsumer openHistory) {
            ComparisonTableModel model = new ComparisonTableModel(markets, against);
            JTable table = new WideTable();
            JPanel filterBarContainer = new JPanel();
            JLabel countLabel = new JLabel(" ");
            FilteredTable.layOut(this, filterBarContainer, new JScrollPane(table), countLabel);
            support = new DataTablePanelSupport<>(appContext.tableServices, "compareMarkets." + markets.stream()
                    .map(market -> String.valueOf(market.id())).collect(Collectors.joining(".")), model, table,
                    filterBarContainer, countLabel, "item", rows);
            support.setEmptyText("Reading the prices...");
            support.init();
            ComparedPriceCells.install(table);
            Clicks.twice(table, point -> model.shownAt(table, table.rowAtPoint(point)),
                    row -> openHistory.accept(row.item().typeId()));
        }

        void reload(String emptyText) {
            support.setEmptyText(emptyText);
            support.reload();
        }
    }
}
