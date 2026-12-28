package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.service.OrePile;
import com.evefarm.service.OreShopping;
import com.evefarm.service.OreShopping.Plan;
import com.evefarm.service.TableServices;
import com.evefarm.ui.Figures.Figure;
import com.evefarm.ui.OreNeedsTableModel.Row;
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
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;

final class RefiningNeedsTab extends JPanel {

    private static final String NOTHING_NEEDED = "The cheapest ore to buy for what you need shows up here.";

    private final PasteBox box;
    private final Figures figures = new Figures();
    private final OrePurchasesTableModel model = new OrePurchasesTableModel();
    private final OreNeedsTableModel needsModel = new OreNeedsTableModel();
    private final JTable table = new JTable();
    private final JTable needsTable = new JTable();
    private final transient EmptyHint hint;
    private final JCheckBox buyMaterials = new JCheckBox("Also buy minerals directly");
    private final JLabel note = UiColors.mutedLabel(" ");
    private final AtomicInteger generation = new AtomicInteger();
    private transient OreMarket.Loaded loaded = OreMarket.Loaded.NOTHING;

    record Result(OrePile pile, Plan plan, List<Row> needs) {

        static Result of(String text, OreMarket.Loaded from, boolean buyMaterials) {
            OrePile pile = OrePile.parse(text, from.catalog());
            Plan plan = OreShopping.plan(pile.materials(), from.catalog(), from.refining(), from.prices(),
                    buyMaterials);
            TreeSet<Integer> typeIds = new TreeSet<>(pile.materials().keySet());
            typeIds.addAll(plan.leftOver().keySet());
            Map<Integer, Long> needed = pile.materials();
            return new Result(pile, plan, typeIds.stream()
                    .map(typeId -> new Row(typeId, from.catalog().materialName(typeId),
                            needed.getOrDefault(typeId, 0L), plan.leftOver().getOrDefault(typeId, 0L),
                            plan.missing().getOrDefault(typeId, 0L)))
                    .toList());
        }

        List<String> leftOut() {
            List<String> leftOut = new ArrayList<>(pile.unknown());
            pile.stacks().forEach(stack -> leftOut.add(stack.name()));
            return leftOut;
        }
    }

    RefiningNeedsTab(TableServices tableServices, SettingsDao settings, IntConsumer openHistory) {
        super(new BorderLayout());
        box = new PasteBox(settings, SettingsDao.REFINING_NEEDS, "What you need",
                "Paste the minerals you need, or the\nshopping list of the Calculator, or type:\n1,000,000 Tritanium",
                text -> recompute());
        SortableTables.withColumnChooser(table, model, "orePurchases", tableServices.columns());
        SortableTables.withColumnChooser(needsTable, needsModel, "oreNeeds", tableServices.columns());
        RefiningParts.finish(tableServices.icons(), table, model);
        RefiningParts.finish(tableServices.icons(), needsTable, needsModel);
        Clicks.twice(table, point -> model.shownAt(table, table.rowAtPoint(point)),
                purchase -> openHistory.accept(purchase.typeId()));
        Clicks.twice(needsTable, point -> needsModel.shownAt(needsTable, needsTable.rowAtPoint(point)),
                row -> openHistory.accept(row.typeId()));
        hint = EmptyHint.in(table, NOTHING_NEEDED);
        EmptyHint.in(needsTable, "What you need, what you get and what is left over.");

        buyMaterials.setToolTipText("Buy a mineral itself where that is cheaper than the ore that has it. Off, "
                + "everything comes from ore");
        buyMaterials.setSelected(!"false".equals(settings.getOrDefault(SettingsDao.REFINING_BUY_MATERIALS, "")));
        buyMaterials.addActionListener(e -> {
            settings.set(SettingsDao.REFINING_BUY_MATERIALS, String.valueOf(buyMaterials.isSelected()));
            recompute();
        });
        JButton copy = new JButton("Copy for Multibuy", Icons.CLIPBOARD);
        copy.setToolTipText("Copy the list, to paste it into Multibuy in EVE");
        copy.addActionListener(e -> ClipboardText.copy(this, model.rows().stream()
                .map(purchase -> purchase.name() + "\t" + purchase.units()).collect(Collectors.joining("\n"))));

        JPanel buying = RefiningParts.titled("Buy", table, note, buyMaterials, copy);
        buying.setBorder(BorderFactory.createEmptyBorder());
        JSplitPane tables = new JSplitPane(JSplitPane.VERTICAL_SPLIT, buying,
                RefiningParts.titled("What it gives", needsTable, UiColors.mutedLabel(" ")));
        tables.setResizeWeight(0.5);
        tables.setBorder(BorderFactory.createEmptyBorder());
        add(RefiningParts.beside(settings, box, figures, tables));
        figures.show(figures(Plan.NOTHING));
    }

    void show(OreMarket.Loaded newlyLoaded) {
        loaded = newlyLoaded;
        recompute();
    }

    private void recompute() {
        if (loaded.isEmpty()) {
            return;
        }
        String text = box.text();
        OreMarket.Loaded from = loaded;
        boolean minerals = buyMaterials.isSelected();
        BackgroundLoader.load(generation, () -> Result.of(text, from, minerals), this::show,
                "the cheapest ore for what you need");
    }

    private void show(Result result) {
        box.showUnknown(result.leftOut());
        figures.show(figures(result.plan()));
        model.setRows(result.plan().purchases());
        needsModel.setRows(result.needs());
        TableStyler.packColumns(table);
        TableStyler.packColumns(needsTable);
        note.setText(result.plan().refiningFees() > 0
                ? "The refinery keeps " + Figures.isk(result.plan().refiningFees()) + " of it" : " ");
        hint.say(result.pile().materials().isEmpty() ? NOTHING_NEEDED
                : "Nothing on sale here gives what you need.");
    }

    static List<Figure> figures(Plan plan) {
        if (plan.purchases().isEmpty()) {
            return List.of(new Figure("Buy the ore and refine it", "-", "", "What the list below costs"),
                    new Figure("Buy the minerals themselves", "-", "", "What they cost, bought directly"),
                    new Figure("You save", "-", "", "How much cheaper the list below is"));
        }
        List<Figure> figures = new ArrayList<>();
        figures.add(new Figure("Buy the ore and refine it", Figures.isk(plan.cost()), haul(plan.volume()),
                "What the list below costs, with what the refinery keeps"));
        Double direct = plan.missing().isEmpty() ? plan.directCost() : null;
        figures.add(new Figure("Buy the minerals themselves",
                plan.directCost() == null ? "-" : Figures.isk(plan.directCost()),
                plan.directCost() == null ? "" : haul(plan.directVolume()), "What they cost, bought directly"));
        double saved = direct == null ? 0 : direct - plan.cost();
        figures.add(direct == null || direct <= 0
                ? new Figure("You save", "-", plan.missing().isEmpty() ? "" : "Not everything is on sale",
                        "How much cheaper the list below is")
                : new Figure("You save", Figures.isk(saved), OreValuesTableModel.percent(saved / direct),
                        "How much cheaper the list below is than the minerals themselves",
                        saved > 0 ? TableStyler.gainColor() : saved < 0 ? TableStyler.lossColor() : null));
        return figures;
    }

    private static String haul(double volume) {
        return MiningTableModel.formatVolume(volume) + " to haul";
    }
}
