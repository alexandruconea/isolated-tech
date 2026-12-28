package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.AssetRow;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreMaterial;
import com.evefarm.service.AssetService;
import com.evefarm.service.CorporationService;
import com.evefarm.service.OreAssets;
import com.evefarm.service.OreAssets.Place;
import com.evefarm.service.OrePile;
import com.evefarm.service.OreValues.Sale;
import com.evefarm.service.RefiningPlan;
import com.evefarm.service.TableServices;
import com.evefarm.ui.Figures.Figure;
import com.evefarm.ui.RefinedMaterialsTableModel.Row;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.ClipboardText;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.column.TableStyler;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class RefiningPileTab extends JPanel {

    private static final int MOST_PLACES = 25;

    private final transient AssetService assetService;
    private final transient CorporationService corporationService;
    private final JButton assetsButton = new JButton("From Assets", Icons.PACKAGE);
    private final PasteBox box;
    private final Figures figures = new Figures();
    private final RefiningPileTableModel model = new RefiningPileTableModel();
    private final RefinedMaterialsTableModel materialsModel = new RefinedMaterialsTableModel();
    private final JTable table = new JTable();
    private final JTable materialsTable = new JTable();
    private final transient EmptyHint hint;
    private final transient EmptyHint materialsHint;
    private final JCheckBox onlyWorthIt = new JCheckBox("Only from what is worth refining");
    private final JLabel volume = UiColors.mutedLabel(" ");
    private final AtomicInteger generation = new AtomicInteger();
    private final AtomicInteger placesGeneration = new AtomicInteger();
    private transient OreMarket.Loaded loaded = OreMarket.Loaded.NOTHING;
    private transient PriceTerms.Terms terms;

    record Result(OrePile pile, RefiningPlan plan, List<Row> materials) {

        static Result of(String text, OreMarket.Loaded from, PriceTerms.Terms terms, boolean onlyWorthIt) {
            OrePile pile = OrePile.parse(text, from.catalog());
            RefiningPlan plan = RefiningPlan.of(pile, from.catalog(), from.refining(), from.prices(), terms.price(),
                    terms.fees(from.fees()), onlyWorthIt);
            return new Result(pile, plan, materials(plan, from, terms));
        }

        private static List<Row> materials(RefiningPlan plan, OreMarket.Loaded from, PriceTerms.Terms terms) {
            return plan.materials().entrySet().stream()
                    .filter(material -> material.getValue() > 0)
                    .map(material -> new Row(material.getKey(), from.catalog().materialName(material.getKey()),
                            material.getValue(), from.prices().price(material.getKey(), terms.price()),
                            material.getValue() * unitVolume(from.catalog(), material.getKey())))
                    .sorted(Comparator.comparing(Row::value, Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();
        }

        private static double unitVolume(OreCatalog catalog, int typeId) {
            OreMaterial material = catalog.materials().get(typeId);
            return material == null ? 0 : material.volume();
        }
    }

    RefiningPileTab(TableServices tableServices, SettingsDao settings, AssetService assetService,
                    CorporationService corporationService, IntConsumer openHistory) {
        super(new BorderLayout());
        this.assetService = assetService;
        this.corporationService = corporationService;
        assetsButton.setToolTipText("Take the ore, the ice and the gas you have somewhere, from your assets");
        assetsButton.addActionListener(e -> choosePlace());
        box = new PasteBox(settings, SettingsDao.REFINING_PILE, "What you have",
                "Copy the ore in your hangar in EVE\nand paste it here, or type it:\n10,000 Veldspar",
                text -> recompute(), assetsButton);
        SortableTables.withColumnChooser(table, model, "refiningPile", tableServices.columns());
        SortableTables.withColumnChooser(materialsTable, materialsModel, "refiningMaterials",
                tableServices.columns());
        RefiningParts.finish(tableServices.icons(), table, model);
        RefiningParts.finish(tableServices.icons(), materialsTable, materialsModel);
        Clicks.twice(table, point -> model.shownAt(table, table.rowAtPoint(point)),
                line -> openHistory.accept(line.stack().typeId()));
        Clicks.twice(materialsTable, point -> materialsModel.shownAt(materialsTable,
                materialsTable.rowAtPoint(point)), row -> openHistory.accept(row.typeId()));
        hint = EmptyHint.in(table, "What you have shows up here, with what it brings refined and sold as it is.");
        materialsHint = EmptyHint.in(materialsTable, "The minerals and the other materials you get.");

        onlyWorthIt.setToolTipText("Count only the materials of what brings more refined than sold");
        onlyWorthIt.setSelected("true".equals(settings.getOrDefault(SettingsDao.REFINING_ONLY_WORTH_IT, "")));
        onlyWorthIt.addActionListener(e -> {
            settings.set(SettingsDao.REFINING_ONLY_WORTH_IT, String.valueOf(onlyWorthIt.isSelected()));
            recompute();
        });
        JButton copy = new JButton("Copy", Icons.CLIPBOARD);
        copy.setToolTipText("Copy the materials and their amounts");
        copy.addActionListener(e -> ClipboardText.copy(this, materialsModel.rows().stream()
                .map(row -> row.name() + "\t" + row.amount()).collect(Collectors.joining("\n"))));

        JPanel materials = RefiningParts.titled("You get", materialsTable, volume, onlyWorthIt, copy);
        JSplitPane tables = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(table), materials);
        tables.setResizeWeight(0.55);
        tables.setBorder(BorderFactory.createEmptyBorder());
        add(RefiningParts.beside(settings, box, figures, tables));
        figures.show(figures(RefiningPlan.NOTHING));
    }

    void show(OreMarket.Loaded newlyLoaded, PriceTerms.Terms newTerms) {
        loaded = newlyLoaded;
        terms = newTerms;
        recompute();
    }

    private void recompute() {
        if (loaded.isEmpty()) {
            return;
        }
        String text = box.text();
        OreMarket.Loaded from = loaded;
        PriceTerms.Terms chosen = terms;
        boolean worthIt = onlyWorthIt.isSelected();
        BackgroundLoader.load(generation, () -> Result.of(text, from, chosen, worthIt), this::show,
                "what the ore refines into");
    }

    private void show(Result result) {
        box.showUnknown(result.pile().unknown());
        figures.show(figures(result.plan()));
        model.setRows(result.plan().lines());
        materialsModel.setRows(result.materials());
        TableStyler.packColumns(table);
        TableStyler.packColumns(materialsTable);
        volume.setText(result.materials().isEmpty() ? " " : OreValuesTableModel.number(
                result.materials().stream().mapToDouble(Row::volume).sum()) + " m3");
        if (onlyWorthIt.isSelected() && !result.plan().lines().isEmpty()) {
            materialsHint.say("Nothing here is worth refining: it brings more sold.");
        } else {
            materialsHint.say("The minerals and the other materials you get.");
        }
        hint.say(result.pile().unknown().isEmpty()
                ? "What you have shows up here, with what it brings refined and sold as it is."
                : "Nothing in the list is ore, ice or gas.");
    }

    static List<Figure> figures(RefiningPlan plan) {
        return List.of(
                figure("Refine it all", plan.refineAll(), "", "What all the materials sell for", false),
                figure("Sell it as it is", plan.sellAll(), "", "What it sells for as you have it", false),
                figure("The best way for each", plan.best(), gain(plan),
                        "Refining what brings more refined, and selling the rest raw or compressed", true));
    }

    private static Figure figure(String label, Sale sale, String note, String toolTip, boolean best) {
        if (sale.value() == null || sale.value() <= 0) {
            return new Figure(label, "-", note, toolTip);
        }
        return new Figure(label, Figures.isk(sale.value()), note,
                sale.doubt() == null ? toolTip : sale.doubt(),
                sale.doubt() != null ? UiColors.muted() : best ? TableStyler.gainColor() : null);
    }

    private static String gain(RefiningPlan plan) {
        if (!plan.best().counts() || !plan.refineAll().counts() || plan.refineAll().value() <= 0) {
            return "";
        }
        double share = plan.best().value() / plan.refineAll().value() - 1;
        return share < 0.0005 ? "the same as refining it all"
                : OreValuesTableModel.percent(share) + " more than refining it all";
    }

    private void choosePlace() {
        OreCatalog catalog = loaded.catalog();
        BackgroundLoader.load(placesGeneration, () -> {
            List<AssetRow> assets = Stream.concat(assetService.getAssetRows().stream(),
                    corporationService.assetRows().stream()).toList();
            return OreAssets.of(assets, catalog);
        }, this::offer, "the ore in your assets");
    }

    private void offer(List<Place> places) {
        JPopupMenu menu = new JPopupMenu();
        List<Place> offered = new ArrayList<>(places.subList(0, Math.min(MOST_PLACES, places.size())));
        if (places.size() > 1) {
            offered.addFirst(OreAssets.everything(places));
        }
        for (Place place : offered) {
            JMenuItem item = new JMenuItem(describe(place));
            item.addActionListener(e -> box.setText(list(place)));
            menu.add(item);
        }
        if (offered.isEmpty()) {
            JMenuItem nothing = new JMenuItem("No ore, ice or gas in your assets");
            nothing.setEnabled(false);
            menu.add(nothing);
        }
        menu.show(assetsButton, 0, assetsButton.getHeight());
    }

    static String describe(Place place) {
        return place.name() + "  ·  " + MiningTableModel.formatVolume(place.volume());
    }

    static String list(Place place) {
        return place.stacks().stream().map(stack -> stack.name() + "\t" + stack.units())
                .collect(Collectors.joining("\n"));
    }
}
