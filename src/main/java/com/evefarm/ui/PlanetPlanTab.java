package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.PlanetAdvisor.Buying;
import com.evefarm.service.PlanetAdvisor.Change;
import com.evefarm.service.PlanetAnalysis.Chosen;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetOption;
import com.evefarm.service.PlanetPlan;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlan.Colony;
import com.evefarm.service.TableServices;
import com.evefarm.ui.CardParts.Column;
import com.evefarm.ui.Figures.Figure;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Sizes;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

import static com.evefarm.ui.CardParts.clipped;
import static com.evefarm.ui.CardParts.muted;
import static com.evefarm.ui.CardParts.row;

final class PlanetPlanTab extends JPanel {

    private static final int PORTRAIT = 32;
    private static final int GAP = 12;
    private static final int SIDE_WIDTH = 370;
    private static final int MOST_CHARACTERS_SHOWN = 12;

    private final transient ItemIconService icons;
    private final Figures figures = new Figures();
    private final JPanel sheet = new JPanel(new BorderLayout());
    private final JScrollPane sheetScroll;
    private final EmptyHint hint = EmptyHint.alone();
    private final PlanetNeedsTableModel needsModel;
    private final JTable needsTable = new WideTable();
    private final PlanetAdviceList adviceList;
    private final JSplitPane split;

    PlanetPlanTab(TableServices tableServices, SettingsDao settings, Planning planning) {
        super(new BorderLayout());
        icons = tableServices.icons();
        needsModel = new PlanetNeedsTableModel((typeId, buy) -> planning.change(setup -> setup.buying(typeId, buy)));
        adviceList = new PlanetAdviceList(change -> planning.change(setup -> with(setup, change)));
        SortableTables.withColumnChooser(needsTable, needsModel, "planetNeeds", tableServices.columns());
        RefiningParts.finish(tableServices.icons(), needsTable, needsModel);

        FillViewportPanel page = new FillViewportPanel(Layouts.border(0, GAP));
        page.setBorder(Borders.empty(8, 12, 12, 12));
        page.add(figures, BorderLayout.NORTH);
        page.add(sheet, BorderLayout.CENTER);
        sheetScroll = new JScrollPane(page);
        sheetScroll.setBorder(BorderFactory.createEmptyBorder());
        Sizes.step(sheetScroll, 24);

        FillViewportPanel advicePage = new FillViewportPanel(new BorderLayout());
        advicePage.add(adviceList, BorderLayout.NORTH);
        JScrollPane adviceScroll = new JScrollPane(advicePage);
        adviceScroll.setBorder(BorderFactory.createEmptyBorder());
        JPanel advice = new JPanel(Layouts.border(0, 2));
        advice.setBorder(Borders.empty(8, 6, 0, 0));
        advice.add(Titles.section("What would bring more"), BorderLayout.NORTH);
        advice.add(adviceScroll, BorderLayout.CENTER);
        JSplitPane side = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                RefiningParts.titled("What it takes", needsTable, new JLabel()), advice);
        side.setResizeWeight(0.55);
        side.setBorder(Borders.empty(0, 0, 8, 8));
        split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, side, sheetScroll);
        split.setBorder(BorderFactory.createEmptyBorder());
        DividerMemory.install(split, settings, SettingsDao.PLANET_PLAN_DIVIDER, SIDE_WIDTH);
        hint.setMinimumSize(new Dimension());
        say("");
    }

    private static PlanetPlanSetup with(PlanetPlanSetup setup, Change change) {
        return change instanceof Buying buying ? setup.buying(buying.typeId(), true)
                : setup.with(setup.leftOutCharacters(), setup.extraCharacters() + 1, setup.startOver());
    }

    void say(String text) {
        hint.say(text);
        showOnly(hint);
    }

    private void showOnly(JComponent shown) {
        if (getComponentCount() != 1 || getComponent(0) != shown) {
            removeAll();
            add(shown, BorderLayout.CENTER);
            revalidate();
            repaint();
        }
    }

    void show(Chosen chosen, PlanetChains chains, PlanetPlanSetup setup, IntFunction<Double> price) {
        PlanetPlan plan = chosen.option().plan();
        figures.show(figures(chosen.option(), setup));
        needsModel.setRows(PlanetNeedsTableModel.rows(plan, chains, setup, price));
        TableStyler.packColumns(needsTable);
        adviceList.show(chosen, chains);
        sheet.removeAll();
        sheet.add(sheet(plan, chains, setup), BorderLayout.NORTH);
        sheet.revalidate();
        showOnly(split);
        sheetScroll.getVerticalScrollBar().setValue(0);
    }

    private JComponent sheet(PlanetPlan plan, PlanetChains chains, PlanetPlanSetup setup) {
        if (!plan.isPossible()) {
            return new JLabel("<html>" + impossible(chains.name(plan.typeId()), setup) + "</html>");
        }
        Map<Colonist, List<Colony>> byColonist = plan.colonies().stream()
                .collect(Collectors.groupingBy(Colony::colonist, LinkedHashMap::new, Collectors.toList()));
        PlanetColonyCard card = new PlanetColonyCard(icons, chains, setup.visitDays());
        Column people = new Column();
        byColonist.entrySet().stream().limit(MOST_CHARACTERS_SHOWN).forEach(own -> {
            people.stack(header(own.getKey(), own.getValue(), chains), GAP);
            JPanel grid = new JPanel(new ResponsiveGrid(GAP));
            own.getValue().forEach(colony -> grid.add(card.component(colony)));
            people.stack(grid, GAP / 2);
        });
        if (byColonist.size() > MOST_CHARACTERS_SHOWN) {
            people.stack(UiColors.mutedLabel("And " + PlanetText.characters(
                    byColonist.size() - MOST_CHARACTERS_SHOWN) + " more, with colonies like these."), GAP);
        }
        return people;
    }

    static String impossible(String product, PlanetPlanSetup setup) {
        return setup.perDay() == null
                ? "Your characters can't make " + product + " there: they have no free colony for it, or none of the "
                + "planets can hold what it takes. The most advanced products are only made on Barren and Temperate "
                + "planets."
                : "That many can't be made there, however many characters you add.";
    }

    private JComponent header(Colonist colonist, List<Colony> colonies, PlanetChains chains) {
        JLabel portrait = new JLabel(colonist.isExtra() ? FontAwesome.icon("user", UiColors::muted, PORTRAIT)
                : icons.liveImage(EveImage.portrait(colonist.characterId()), PORTRAIT));
        JLabel name = clipped(colonist.name());
        Titles.headline(name);
        JLabel detail = muted(clipped(PlanetText.colonies(colonies.size()) + ", command centers of level "
                + colonist.commandCenter().level() + "  ·  " + colonies.stream()
                .flatMap(colony -> PlanetColonyCard.jobs(colony, chains).stream()).distinct()
                .collect(Collectors.joining(", "))));
        JPanel texts = new JPanel(new GridLayout(2, 1));
        texts.add(name);
        texts.add(detail);
        return row(portrait, texts, null);
    }

    static List<Figure> figures(PlanetOption option, PlanetPlanSetup setup) {
        PlanetPlan plan = option.plan();
        if (!plan.isPossible()) {
            return List.of();
        }
        List<Figure> figures = new ArrayList<>();
        figures.add(new Figure(option.item().name() + " a day", PlanetText.units(plan.perDay()),
                PlanetText.units(plan.perHour()) + " an hour",
                setup.perDay() == null ? "As many as your characters can make" : "As many as you asked for"));
        figures.add(profit(option));
        long characters = plan.colonies().stream().map(Colony::colonist).distinct().count();
        figures.add(new Figure("Colonies", String.valueOf(plan.colonies().size()),
                "of " + PlanetText.characters(characters)
                        + (plan.extraColonists() == 0 ? "" : ", " + plan.extraColonists() + " new"),
                plan.factoryColonies() == 0 ? "Each makes its part from what it extracts"
                        : plan.factoryColonies() + " of them turn what the others bring into the product"));
        figures.add(new Figure("Set-up cost", Figures.isk(plan.money().setup()), option.daysToPayBack() == null ? ""
                : "earned back in " + PlanetText.days(option.daysToPayBack()),
                "The command centers, their upgrades and the buildings"));
        figures.add(new Figure("Haul", MiningTableModel.formatVolume(plan.haul().volumePerDay() * setup.visitDays()),
                "a visit, " + PlanetProductsTableModel.trip(plan.haul()),
                "What you carry between the colonies, the market and back each time, and how far it is to visit "
                        + "them all"));
        return figures;
    }

    private static Figure profit(PlanetOption option) {
        PlanetPlan.Money money = option.plan().money();
        Double profit = money.profit();
        if (profit == null) {
            return new Figure("ISK a day", "-", "without a price", "The market above has no price for all of it");
        }
        String toolTip = "Sold for " + Figures.isk(money.sales()) + " a day\nBought for "
                + Figures.isk(money.purchases()) + "\nCustoms taxes " + Figures.isk(money.customs());
        return option.doubt() == null
                ? new Figure("ISK a day", Figures.isk(profit), "after customs taxes", toolTip,
                profit >= 0 ? TableStyler.gainColor() : TableStyler.lossColor())
                : new Figure("ISK a day", Figures.isk(profit), "more than the market takes",
                option.doubt() + "\n" + toolTip, UiColors.muted());
    }
}
