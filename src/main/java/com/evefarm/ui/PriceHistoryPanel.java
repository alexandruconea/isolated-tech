package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.ItemType;
import com.evefarm.model.MarketPlace;
import com.evefarm.service.MarketPlaces;
import com.evefarm.service.PriceCatalog;
import com.evefarm.service.PriceGroup;
import com.evefarm.service.PriceHistoryService.Histories;
import com.evefarm.service.PriceListService;
import com.evefarm.service.PriceListService.Item;
import com.evefarm.service.PriceListService.Row;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.InlineCompletion;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.column.ColumnCopySupport;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.util.Completions;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Rectangle;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

final class PriceHistoryPanel extends TabPanel {

    private static final int LIST_WIDTH = 550;
    private static final double LIST_SHARE = 0.4;
    private static final int SUGGESTIONS = 12;

    private final AppContext appContext;
    private final SettingsDao settings;
    private final MarketCombo regionCombo;
    private final JComboBox<PriceGroup> groupCombo = new JComboBox<>(PriceGroup.values());
    private final JTextField findField = new JTextField(20);
    private final JLabel status = new ClippedLabel();
    private final PriceListTableModel model = new PriceListTableModel();
    private final JTable table = new WideTable();
    private final EmptyHint hint;
    private final PriceDetails details;
    private final AtomicInteger generation = new AtomicInteger();
    private Map<String, Integer> idByName = Map.of();
    private List<String> names = List.of();
    private Integer wanted;
    private boolean filling;

    private record Loaded(PriceGroup group, MarketPlace region, List<Item> items, Histories histories,
                          List<Row> rows) {
    }

    PriceHistoryPanel(AppContext appContext) {
        super(new BorderLayout());
        this.appContext = appContext;
        this.settings = appContext.settingsDao;
        regionCombo = new MarketCombo(settings, SettingsDao.PRICE_HISTORY_REGION, MarketPlaces.regions(),
                MarketPlaces.regionOf(MarketPlace.JITA), () -> load(false));
        details = new PriceDetails(appContext.tableServices, appContext.settingsDao, appContext.priceHistoryService,
                appContext.marketPriceService, this::toggleYours);
        SortableTables.withColumnChooser(table, model, "priceList", appContext.tableColumnStateDao);
        EveEntityCells.install(table, appContext.itemIconService);
        Sparkline.install(table);
        ColumnCopySupport.install(table, model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setColumnSelectionAllowed(false);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !filling) {
                showSelected(false);
            }
        });
        hint = EmptyHint.in(table, "Reading the items...");
        groupCombo.setSelectedItem(settings.getEnum(SettingsDao.PRICE_HISTORY_GROUP, PriceGroup.class)
                .orElse(PriceGroup.MINERALS));
        int saved = settings.getInt(SettingsDao.PRICE_HISTORY_ITEM, 0);
        wanted = saved > 0 ? saved : null;
        buildUi();
    }

    private void buildUi() {
        regionCombo.setToolTipText("The region whose trades you see. EVE counts them by region, not by station");
        ComboSizing.options(groupCombo);
        groupCombo.setToolTipText("What to list. Your list holds the items you add to it");
        groupCombo.addActionListener(e -> {
            if (!filling) {
                wanted = null;
                load(false);
            }
        });
        Inputs.search(findField, "Find any item");
        ComboSizing.input(findField);
        findField.setToolTipText("Any item sold on the market. One that is in none of the lists goes into yours");
        SuggestionPopup.install(findField, InlineCompletion.Use.KNOWN_NAME,
                text -> Completions.matching(text, names, SUGGESTIONS), name -> name, name -> "");
        findField.addActionListener(e -> find());
        JButton refreshButton = new JButton("Refresh Prices", Icons.REFRESH);
        refreshButton.setToolTipText("Read the orders listed now again. EVE counts the trades of a day once, after "
                + "11:00 EVE time the next day");
        refreshButton.addActionListener(e -> load(true));

        JPanel controls = new JPanel(new WrapFlowLayout(0, 4));
        controls.add(OreTermsBar.part("Region", regionCombo));
        controls.add(OreTermsBar.part("Show", groupCombo));
        controls.add(WrapFlowLayout.group(findField));
        JPanel actions = new JPanel(Layouts.flow(FlowLayout.RIGHT, 8, 4));
        actions.add(refreshButton);
        JPanel top = new JPanel(new BorderLayout());
        top.add(controls, BorderLayout.CENTER);
        top.add(actions, BorderLayout.EAST);
        status.setForeground(UiColors.muted());
        status.setBorder(Borders.empty(0, 6, 0, 0));
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBorder(Borders.empty(4, 6, 4, 12));
        bar.add(top, BorderLayout.NORTH);
        bar.add(status, BorderLayout.SOUTH);

        JPanel list = new JPanel(new BorderLayout());
        list.setBorder(Borders.empty(8, 8, 8, 4));
        list.add(new JScrollPane(table), BorderLayout.CENTER);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, list, details);
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setResizeWeight(LIST_SHARE);
        DividerMemory.install(split, settings, SettingsDao.PRICE_HISTORY_DIVIDER, LIST_WIDTH);
        add(bar, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
    }

    @Override
    void onFirstShown() {
        onShown();
    }

    @Override
    void onShown() {
        load(false);
        if (names.isEmpty()) {
            BackgroundLoader.load(new AtomicInteger(), appContext.priceListService::everythingOnTheMarket,
                    this::showNames, "the names of the items");
        }
    }

    private void showNames(List<ItemType> everything) {
        Map<String, Integer> ids = new HashMap<>();
        everything.forEach(type -> ids.put(type.typeName().toLowerCase(Locale.ROOT), type.typeId()));
        idByName = ids;
        names = Completions.shortestFirst(everything.stream().map(ItemType::typeName));
    }

    void open(int typeId) {
        wanted = typeId;
        findField.setText("");
        load(false);
    }

    private void find() {
        String name = findField.getText().strip();
        Integer typeId = idByName.get(name.toLowerCase(Locale.ROOT));
        if (typeId != null) {
            open(typeId);
        } else if (!name.isEmpty()) {
            Inputs.reject(findField, names.isEmpty() ? "The names of the items aren't downloaded yet"
                    : "Nothing on the market is called that");
        }
    }

    private PriceGroup group() {
        return (PriceGroup) groupCombo.getSelectedItem();
    }

    private void load(boolean again) {
        int current = generation.incrementAndGet();
        MarketPlace region = regionCombo.place();
        PriceGroup chosen = group();
        Integer opened = wanted;
        status.setText("Reading the prices of " + region.name() + "...");
        BackgroundLoader.load(current, generation, () -> readSaved(chosen, opened, region), saved -> {
            show(saved, again);
            if (saved.histories().unread().isEmpty()) {
                status.setText(status(saved.region(), saved.histories()));
            } else {
                readNew(current, saved);
            }
        }, "the price history", failure -> status.setText("Couldn't read the items - see the log."));
    }

    private Loaded readSaved(PriceGroup chosen, Integer opened, MarketPlace region) {
        PriceListService lists = appContext.priceListService;
        PriceCatalog catalog = lists.catalog(chosen);
        PriceGroup group = chosen;
        if (opened != null && !holds(chosen, opened, catalog)) {
            group = PriceGroup.of(opened, catalog);
            if (group == PriceGroup.YOURS) {
                lists.add(opened);
            }
        }
        List<Item> items = lists.items(group, catalog);
        return loaded(group, region, items, appContext.priceHistoryService.saved(region.id(), ids(items), from()));
    }

    private boolean holds(PriceGroup group, int typeId, PriceCatalog catalog) {
        return group == PriceGroup.YOURS ? appContext.priceListService.own().contains(typeId)
                : group.items(catalog).stream().anyMatch(item -> item.typeId() == typeId);
    }

    private static List<Integer> ids(List<Item> items) {
        return items.stream().map(Item::typeId).toList();
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    private static LocalDate from() {
        return today().minusDays(PriceListService.DAYS_READ);
    }

    private static Loaded loaded(PriceGroup group, MarketPlace region, List<Item> items, Histories histories) {
        return new Loaded(group, region, items, histories, PriceListService.rows(items, histories, today()));
    }

    private void readNew(int current, Loaded saved) {
        BackgroundLoader.load(current, generation, () -> loaded(saved.group(), saved.region(), saved.items(),
                appContext.priceHistoryService.read(saved.region().id(), ids(saved.items()), from(), (done, total) -> {
                    if (done % 5 == 0) {
                        SwingUtilities.invokeLater(() -> {
                            if (current == generation.get()) {
                                status.setText("Reading what was traded in " + saved.region().name() + ": " + done
                                        + " of " + total);
                            }
                        });
                    }
                })), read -> {
            generation.incrementAndGet();
            show(read, false);
            status.setText(status(read.region(), read.histories()));
        }, "the price history", failure -> status.setText("Couldn't read what was traded - see the log."));
    }

    static String status(MarketPlace region, Histories histories) {
        LocalDate last = histories.byType().values().stream().filter(days -> !days.isEmpty())
                .map(days -> days.getLast().day()).max(LocalDate::compareTo).orElse(null);
        String status = last == null ? "Nothing here was traded in " + region.name() + " lately."
                : "Trades in " + region.name() + " up to " + last + ".";
        int unread = histories.unread().size();
        return unread == 0 ? status : status + " Couldn't read " + unread + " of the items - see the log.";
    }

    private void show(Loaded loaded, boolean again) {
        filling = true;
        try {
            groupCombo.setSelectedItem(loaded.group());
            settings.set(SettingsDao.PRICE_HISTORY_GROUP, loaded.group().name());
            hint.say(loaded.group() == PriceGroup.YOURS
                    ? "Your list is empty. Find an item above to add it." : "The items couldn't be read - see the log.");
            model.setRows(loaded.rows());
            TableStyler.packColumns(table);
            select(loaded.items());
        } finally {
            filling = false;
        }
        showSelected(again);
    }

    private void select(List<Item> items) {
        int index = IntStream.range(0, items.size())
                .filter(i -> wanted != null && items.get(i).typeId() == wanted).findFirst().orElse(0);
        if (!items.isEmpty()) {
            int row = table.convertRowIndexToView(index);
            table.setRowSelectionInterval(row, row);
            Rectangle cell = table.getCellRect(row, 0, true);
            table.scrollRectToVisible(cell);
        }
    }

    private void showSelected(boolean again) {
        Row row = model.shownAt(table, table.getSelectedRow());
        if (row == null) {
            if (model.getRowCount() == 0) {
                details.clear("Choose an item on the left.");
            }
            return;
        }
        wanted = row.item().typeId();
        settings.set(SettingsDao.PRICE_HISTORY_ITEM, String.valueOf(wanted));
        details.show(row.item(), regionCombo.place(), appContext.priceListService.own().contains(wanted), again);
    }

    private void toggleYours(int typeId) {
        PriceListService lists = appContext.priceListService;
        boolean yours = lists.own().contains(typeId);
        if (yours) {
            lists.remove(typeId);
        } else {
            lists.add(typeId);
        }
        if (group() == PriceGroup.YOURS) {
            wanted = null;
            load(false);
        } else {
            details.showYours(!yours);
        }
    }
}
