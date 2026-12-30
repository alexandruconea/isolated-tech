package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.model.TypeQuantity;
import com.evefarm.service.BuildPlanner;
import com.evefarm.service.BuildPlanner.Plan;
import com.evefarm.service.IndustryCalculator;
import com.evefarm.service.IndustryCalculator.MaterialLine;
import com.evefarm.service.IndustryService;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.TableServices;
import com.evefarm.service.TradeHubService;
import com.evefarm.ui.base.ClipboardText;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.column.ColumnCopySupport;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.util.Text;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

final class IndustryProductionTabs {

    private static final String MATERIALS_KEY = "industryMaterials";
    private static final String DECRYPTORS_KEY = "industryDecryptors";
    private static final String BUILD_KEY = "industryBuildOrBuy";
    private static final String SHOPPING_KEY = "industryShoppingList";
    private static final String CHAIN_KEY = "industryChain";
    private static final int DEFAULT_COMPONENT_ME = 10;
    private static final int DEFAULT_COMPONENT_TE = 20;

    private final SettingsDao settings;
    private final Runnable onChange;
    private final BiConsumer<IndustryService.Result, IndustryService.Option> onOption;
    private final Consumer<String> hint;
    private final IndustryMarketsTab marketsTab;
    private final IndustryMaterialsTableModel materialsModel = new IndustryMaterialsTableModel();
    private final JTable materialsTable = new JTable(materialsModel);
    private final BuildOrBuyTableModel buildModel = new BuildOrBuyTableModel(this::chooseSource);
    private final JTable buildTable = new JTable(buildModel);
    private final ShoppingListTableModel shoppingModel = new ShoppingListTableModel();
    private final JTable shoppingTable = new JTable(shoppingModel);
    private final ChainTableModel chainModel = new ChainTableModel();
    private final ChainTable chainTable = new ChainTable(chainModel);
    private final JComboBox<BuildPlanner.Surplus> surplusCombo = new JComboBox<>(BuildPlanner.Surplus.values());
    private final JSpinner componentMeSpinner =
            Inputs.whole(new SpinnerNumberModel(DEFAULT_COMPONENT_ME, 0, IndustryCalculator.MAX_ME, 1));
    private final JSpinner componentTeSpinner =
            Inputs.whole(new SpinnerNumberModel(DEFAULT_COMPONENT_TE, 0, IndustryCalculator.MAX_TE, 2));
    private final Map<Integer, Boolean> buildChoices = new HashMap<>();
    private final DecryptorOptionsTableModel decryptorModel = new DecryptorOptionsTableModel();
    private final JTable decryptorTable = new JTable(decryptorModel);
    private final JPanel inventionPanel = new JPanel(Layouts.border(0, 4));
    private final JPanel chainPanel = new JPanel(Layouts.border(0, 4));
    private final JTabbedPane tabs = new JTabbedPane();
    private final JButton multibuyButton = new JButton("Copy for Multibuy", Icons.CLIPBOARD);

    private IndustryService.Result result;
    private int calculatedRuns;
    private int shownOption;

    IndustryProductionTabs(TableServices tableServices, SettingsDao settings, TradeHubService tradeHubService,
                           Runnable onChange, BiConsumer<IndustryService.Result, IndustryService.Option> onOption,
                           Consumer<String> hint) {
        this.settings = settings;
        this.onChange = onChange;
        this.onOption = onOption;
        this.hint = hint;
        marketsTab = new IndustryMarketsTab(tradeHubService, tableServices.columns());
        layOut();
        restore();
        for (JSpinner spinner : List.of(componentMeSpinner, componentTeSpinner)) {
            spinner.addChangeListener(e -> onChange.run());
        }
        surplusCombo.addActionListener(e -> onChange.run());
        multibuyButton.addActionListener(e -> copyMultibuy());
        installTables(tableServices.columns(), tableServices.icons());
        tabs.addChangeListener(e -> loadShownMarkets());
    }

    JTabbedPane tabs() {
        return tabs;
    }

    int componentMe() {
        return (Integer) componentMeSpinner.getValue();
    }

    int componentTe() {
        return (Integer) componentTeSpinner.getValue();
    }

    BuildPlanner.Surplus surplus() {
        return (BuildPlanner.Surplus) surplusCombo.getSelectedItem();
    }

    Map<Integer, Boolean> buildChoices() {
        return Map.copyOf(buildChoices);
    }

    void forgetBuildChoices() {
        buildChoices.clear();
    }

    void save() {
        settings.set(SettingsDao.INDUSTRY_COMPONENT_ME, String.valueOf(componentMe()));
        settings.set(SettingsDao.INDUSTRY_COMPONENT_TE, String.valueOf(componentTe()));
        settings.set(SettingsDao.INDUSTRY_SURPLUS, surplus().name());
    }

    void show(IndustryService.Result calculated, int runs) {
        result = calculated;
        calculatedRuns = runs;
        shownOption = calculated.bestIndex();
        showInventionTab(calculated.invented());
        decryptorModel.setRows(calculated.invented() ? calculated.options() : List.of());
        TableStyler.packColumns(decryptorTable);
        if (calculated.invented()) {
            int row = decryptorTable.convertRowIndexToView(shownOption);
            decryptorTable.setRowSelectionInterval(row, row);
        }
        showOption();
    }

    private void restore() {
        settings.getEnum(SettingsDao.INDUSTRY_SURPLUS, BuildPlanner.Surplus.class)
                .ifPresent(surplusCombo::setSelectedItem);
        componentMeSpinner.setValue(savedLevel(SettingsDao.INDUSTRY_COMPONENT_ME, DEFAULT_COMPONENT_ME,
                IndustryCalculator.MAX_ME));
        componentTeSpinner.setValue(savedLevel(SettingsDao.INDUSTRY_COMPONENT_TE, DEFAULT_COMPONENT_TE,
                IndustryCalculator.MAX_TE));
    }

    private int savedLevel(String key, int fallback, int max) {
        return Math.clamp(settings.getInt(key, fallback), 0, max);
    }

    private void installTables(TableColumnStateDao columns, ItemIconService itemIconService) {
        SortableTables.withColumnChooser(materialsTable, materialsModel, MATERIALS_KEY, columns);
        ColumnCopySupport.install(materialsTable, materialsModel);
        SortableTables.withColumnChooser(buildTable, buildModel, BUILD_KEY, columns);
        ColumnCopySupport.install(buildTable, buildModel);
        TableRowSorter<ChainTableModel> chainSorter = SortableTables.withColumnChooser(chainTable, chainModel,
                CHAIN_KEY, columns);
        chainTable.showAsCards();
        for (int column = 0; column < chainModel.getColumnCount(); column++) {
            chainSorter.setSortable(column, false);
        }
        ColumnCopySupport.install(chainTable, chainModel);
        SortableTables.withColumnChooser(shoppingTable, shoppingModel, SHOPPING_KEY, columns);
        ColumnCopySupport.install(shoppingTable, shoppingModel);
        decryptorTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        SortableTables.withColumnChooser(decryptorTable, decryptorModel, DECRYPTORS_KEY, columns);
        decryptorTable.getSelectionModel().addListSelectionListener(e -> {
            int row = decryptorTable.getSelectedRow();
            if (e.getValueIsAdjusting() || row < 0 || result == null) {
                return;
            }
            int option = decryptorTable.convertRowIndexToModel(row);
            if (option != shownOption) {
                shownOption = option;
                showOption();
            }
        });
        for (JTable table : List.of(materialsTable, buildTable, chainTable, shoppingTable, decryptorTable)) {
            EveEntityCells.install(table, itemIconService);
        }
    }

    private void chooseSource(int typeId, boolean build) {
        buildChoices.put(typeId, build);
        onChange.run();
    }

    private void showInventionTab(boolean shown) {
        int index = tabs.indexOfComponent(inventionPanel);
        if (shown && index < 0) {
            tabs.insertTab("Invention", null, inventionPanel, "Click a decryptor to see its materials and "
                    + "numbers. The most profitable one is chosen for you.",
                    tabs.indexOfComponent(marketsTab.panel()));
        } else if (!shown && index >= 0) {
            tabs.removeTabAt(index);
        }
    }

    private void showOption() {
        IndustryService.Option option = result.options().get(shownOption);
        showMaterials(option.plan());
        showBuildAndShopping(option.stocked());
        showChain(option);
        onOption.accept(result, option);
        marketsTab.use(result, option);
        loadShownMarkets();
    }

    private void loadShownMarkets() {
        if (tabs.getSelectedComponent() == marketsTab.panel()) {
            marketsTab.load();
        }
    }

    private void showMaterials(Plan plan) {
        List<IndustryMaterialsTableModel.Row> rows = new ArrayList<>();
        for (MaterialLine line : plan.materials()) {
            String source = plan.component(line.typeId()).map(component -> component.built() ? "Build" : "Buy")
                    .orElse("");
            rows.add(new IndustryMaterialsTableModel.Row(line.typeId(), name(line.typeId()), line.quantity(),
                    line.unitPrice(), line.total(), source));
        }
        materialsModel.setRows(rows);
        TableStyler.packColumns(materialsTable);
    }

    private void showBuildAndShopping(Plan stocked) {
        buildModel.setRows(stocked.components().stream()
                .map(component -> new BuildOrBuyTableModel.Row(component.typeId(), name(component.typeId()),
                        component.reaction(), component.needed(), component.fromStock(), component.runs(),
                        component.surplus(), component.marketPrice(), component.buildPrice(), component.built(),
                        component.time()))
                .toList());
        TableStyler.packColumns(buildTable);
        shoppingModel.setRows(stocked.shopping().stream()
                .map(purchase -> new ShoppingListTableModel.Row(purchase.typeId(), name(purchase.typeId()),
                        purchase.needed(), purchase.inStock(), purchase.unitPrice()))
                .toList());
        TableStyler.packColumns(shoppingTable);
    }

    private void showChain(IndustryService.Option option) {
        Plan stocked = option.stocked();
        Map<Integer, Integer> stepOf = new HashMap<>();
        int number = 2;
        for (BuildPlanner.Step step : stocked.steps()) {
            for (BuildPlanner.Component job : step.jobs()) {
                stepOf.put(job.typeId(), number);
            }
            number++;
        }
        Map<Integer, BuildPlanner.Purchase> bought = stocked.shopping().stream()
                .collect(Collectors.toMap(BuildPlanner.Purchase::typeId, purchase -> purchase, (a, b) -> a));
        Function<List<TypeQuantity>, List<ChainTableModel.Input>> inputs = materials -> materials.stream()
                .map(material -> new ChainTableModel.Input(material.typeId(), name(material.typeId()),
                        material.quantity(), ChainTableModel.source(stepOf.get(material.typeId()),
                        bought.get(material.typeId()), stocked.component(material.typeId()).orElse(null))))
                .toList();
        List<ChainTableModel.Job> jobs = new ArrayList<>();
        number = 2;
        for (BuildPlanner.Step step : stocked.steps()) {
            String label = String.format(Locale.US, "Step %d · %s", number++,
                    PlanTableModel.formatDuration(step.time()));
            for (BuildPlanner.Component job : step.jobs()) {
                jobs.add(new ChainTableModel.Job(label, job.typeId(), name(job.typeId()),
                        job.reaction() ? "Reaction" : "Manufacturing", job.runs(), job.produced(), job.needed(),
                        job.fromStock(), job.surplus(), job.time(), inputs.apply(job.inputs())));
            }
        }
        IndustryCalculator.Manufacturing main = option.manufacturing();
        jobs.add(new ChainTableModel.Job(String.format(Locale.US, "Step %d · final", number), result.productId(),
                result.productName(), "Manufacturing", calculatedRuns, main.units(), main.units(), 0, 0, main.time(),
                inputs.apply(option.plan().materials().stream()
                        .map(line -> new TypeQuantity(line.typeId(), line.quantity())).toList())));
        chainModel.setJobs(jobs);
        TableStyler.packColumns(chainTable);
        long toBuy = stocked.shopping().stream().filter(purchase -> purchase.toBuy() > 0).count();
        String first = toBuy == 0 ? "Step 1: nothing to buy, your stock covers it."
                : "Step 1: buy the " + items(toBuy) + " of the Shopping list.";
        tabs.setToolTipTextAt(tabs.indexOfComponent(chainPanel),
                first + " Then run the steps in order - the jobs of one step run side by side.");
    }

    private String name(int typeId) {
        return result.names().getOrDefault(typeId, "Type #" + typeId);
    }

    private void copyMultibuy() {
        StringBuilder text = new StringBuilder();
        int copied = 0;
        for (ShoppingListTableModel.Row row : shoppingModel.rows()) {
            if (row.toBuy() > 0) {
                text.append(row.name()).append('\t').append(row.toBuy()).append('\n');
                copied++;
            }
        }
        if (copied == 0) {
            hint.accept("Nothing left to buy - your stock covers the whole shopping list.");
            return;
        }
        if (ClipboardText.copy(tabs, text.toString())) {
            hint.accept("Copied " + items(copied) + " of the shopping list - paste them into Multibuy in EVE.");
        }
    }

    private static String items(long count) {
        return Text.count(count, "item");
    }

    private void layOut() {
        componentMeSpinner.setToolTipText("The ME of your component blueprints");
        componentTeSpinner.setToolTipText("The TE of your component blueprints");
        surplusCombo.setToolTipText("What happens to what a job makes beyond what you need, such as most of a "
                + "reaction's output");
        multibuyButton.setToolTipText("Copies the shopping list: everything you need to buy");

        JPanel buildHeader = new JPanel(Layouts.flow(FlowLayout.LEFT, 8, 2));
        buildHeader.add(UiColors.mutedLabel("Component blueprints"));
        buildHeader.add(UiColors.mutedLabel("ME"));
        ComboSizing.input(componentMeSpinner);
        buildHeader.add(componentMeSpinner);
        buildHeader.add(UiColors.mutedLabel("TE"));
        ComboSizing.input(componentTeSpinner);
        buildHeader.add(componentTeSpinner);
        buildHeader.add(UiColors.mutedLabel("   Surplus"));
        ComboSizing.options(surplusCombo);
        buildHeader.add(surplusCombo);
        JPanel buildPanel = new JPanel(Layouts.border(0, 4));
        buildPanel.add(buildHeader, BorderLayout.NORTH);
        buildPanel.add(new JScrollPane(buildTable), BorderLayout.CENTER);
        JPanel shoppingHeader = new JPanel(new BorderLayout());
        shoppingHeader.setBorder(Borders.empty(2, 8, 2, 2));
        shoppingHeader.add(multibuyButton, BorderLayout.EAST);
        JPanel shoppingPanel = new JPanel(Layouts.border(0, 4));
        shoppingPanel.add(shoppingHeader, BorderLayout.NORTH);
        shoppingPanel.add(new JScrollPane(shoppingTable), BorderLayout.CENTER);
        inventionPanel.add(new JScrollPane(decryptorTable), BorderLayout.CENTER);
        JPanel chainHeader = new JPanel(Layouts.flow(FlowLayout.LEFT, 8, 2));
        chainHeader.add(chainTable.openAll("Show what every job uses"));
        chainHeader.add(chainTable.closeAll("Show only the jobs"));
        chainHeader.add(UiColors.mutedLabel("Click a job to see what it uses"));
        chainPanel.add(chainHeader, BorderLayout.NORTH);
        chainPanel.add(new JScrollPane(chainTable), BorderLayout.CENTER);

        tabs.addTab("Materials", null, new JScrollPane(materialsTable), "What the final job uses, with "
                + "the price you pay for each and whether you build it or buy it");
        tabs.addTab("Build or buy", null, buildPanel, "Every item you could make, with its market price "
                + "and build cost. Tick Build to make an item yourself.");
        tabs.addTab("Chain", null, chainPanel, "The order to build in: buy the Shopping list, then run "
                + "the steps in order - the jobs of one step run side by side.");
        tabs.addTab("Shopping list", null, shoppingPanel, "Everything you still need to buy. In Stock is "
                + "what your characters already have - choose it in Stock.");
        tabs.addTab("Markets", null, marketsTab.panel(), "What it sells for in Jita, Amarr, Dodixie, Hek and "
                + "Rens, and where selling what you build pays most. Read from EVE every 5 minutes.");
    }
}
