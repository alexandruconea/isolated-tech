package com.evefarm.ui;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetPlan;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.service.PlanetTemplateLinks;
import com.evefarm.service.PlanetTemplateOption;
import com.evefarm.service.PlanetTemplateOption.Spot;
import com.evefarm.service.PlanetTemplateService;
import com.evefarm.service.PlanetTemplateWork;
import com.evefarm.service.PlanetTemplateWork.Flow;
import com.evefarm.service.TableServices;
import com.evefarm.ui.CardParts.Column;
import com.evefarm.ui.Figures.Figure;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Sizes;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import static com.evefarm.ui.CardParts.clipped;
import static com.evefarm.ui.CardParts.muted;
import static com.evefarm.ui.CardParts.row;

final class PlanetTemplateDetails extends JPanel {

    private static final int PICTURE = 40;
    private static final int NOTE_ICON = 14;
    private static final int GAP = 10;
    private static final int PLANETS_HEIGHT = 190;
    private static final int LEAST_TITLE = 260;
    private static final double ENOUGH = 0.95;

    interface Actions {

        void copy(Stored template);

        void save(Stored fitted);

        void keep(Stored own);

        void edit(PlanetTemplateOption option, Spot spot);
    }

    record Shown(PlanetTemplateOption option, PlanetChains chains, Colonist builder, PlanetPlanSetup setup,
                 boolean hasPlace) {
    }

    private final transient ItemIconService icons;
    private final transient Actions actions;
    private final JLabel picture = new JLabel();
    private final JLabel name = clipped(" ");
    private final JLabel buildings = muted(clipped(" "));
    private final JButton copyButton = new JButton("Copy for EVE", Icons.CLIPBOARD);
    private final JButton saveButton = new JButton("Save a Fitted Copy", Icons.SAVE);
    private final JButton editButton = new JButton("Edit...", Icons.EDIT);
    private final Figures figures = new Figures();
    private final JPanel notes = new JPanel(new BorderLayout());
    private final PlanetTemplateDrawing drawing;
    private final PlanetTemplateSpotsTableModel spotsModel = new PlanetTemplateSpotsTableModel();
    private final JTable spotsTable = new WideTable();
    private final transient EmptyHint spotsHint;
    private final JLabel spotsNote = UiColors.mutedLabel(" ");
    private final JPanel head = new JPanel(new BorderLayout());
    private final JScrollPane planets = new JScrollPane(spotsTable);
    private final EmptyHint hint = EmptyHint.alone();
    private final JScrollPane scroll;
    private transient Shown shown;
    private boolean filling;

    PlanetTemplateDetails(TableServices tableServices, Actions actions) {
        super(new BorderLayout());
        this.icons = tableServices.icons();
        this.actions = actions;
        drawing = new PlanetTemplateDrawing(icons);
        SortableTables.withColumnChooser(spotsTable, spotsModel, "planetTemplateSpots", tableServices.columns());
        RefiningParts.finish(icons, spotsTable, spotsModel);
        spotsTable.setColumnSelectionAllowed(false);
        spotsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        spotsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!filling && !e.getValueIsAdjusting()) {
                showSpot();
            }
        });
        spotsHint = EmptyHint.in(spotsTable);
        copyButton.setToolTipText("Copy the template. In EVE, open the colony templates on the planet and choose Load "
                + "from clipboard under Import & Export");
        copyButton.addActionListener(e -> actions.copy(shown.option().fileFor(spot())));
        saveButton.addActionListener(e -> {
            if (shown.option().isOwn()) {
                actions.keep(shown.option().fileFor(spot()));
            } else {
                actions.save(fitted(spot()));
            }
        });
        editButton.setToolTipText("Change its buildings, their links and what they make");
        editButton.addActionListener(e -> actions.edit(shown.option(), spot()));
        Titles.headline(name);
        Sizes.leastWidth(name, 0);

        JPanel texts = CardParts.transparent(new JPanel(new GridLayout(2, 1)));
        texts.add(name);
        texts.add(buildings);
        JPanel buttons = new JPanel(new WrapFlowLayout(6, 4));
        buttons.add(copyButton);
        buttons.add(saveButton);
        buttons.add(editButton);
        notes.setOpaque(false);
        head.add(new TitleWithButtons(row(picture, texts, null), buttons, LEAST_TITLE), BorderLayout.CENTER);
        Sizes.prefer(planets, PlanetTemplateDrawing.LEAST_WIDTH, PLANETS_HEIGHT);
        Sizes.least(planets, PlanetTemplateDrawing.LEAST_WIDTH, PLANETS_HEIGHT);
        Column about = new Column();
        about.stack(spotsNote, 4);
        about.stack(figures, 4);
        about.stack(notes, 0);
        about.stack(drawing, GAP);
        FillViewportPanel page = new FillViewportPanel(Layouts.border(0, 4));
        page.setBorder(Borders.empty(6, 6, 8, 8));
        page.add(head, BorderLayout.NORTH);
        page.add(planets, BorderLayout.CENTER);
        page.add(about, BorderLayout.SOUTH);
        scroll = new JScrollPane(page);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        Sizes.step(scroll, 24);
        hint.setMinimumSize(new Dimension());
        say("");
    }

    // the table of planets starts where the one beside it does
    void levelWith(JComponent in, JComponent aboveTable, JComponent table) {
        SameTop.of(in, aboveTable, table, head, planets);
    }

    void say(String text) {
        shown = null;
        hint.say(text);
        showOnly(hint);
    }

    private void showOnly(JComponent part) {
        if (getComponentCount() != 1 || getComponent(0) != part) {
            removeAll();
            add(part, BorderLayout.CENTER);
            revalidate();
            repaint();
        }
    }

    void show(Shown newlyShown) {
        Spot before = shown != null && shown.option().name().equals(newlyShown.option().name())
                && shown.option().isOwn() == newlyShown.option().isOwn() ? spot() : null;
        shown = newlyShown;
        PlanetTemplateOption option = shown.option();
        picture.setIcon(icons.liveImage(EveImage.item(option.most().takenAway().keySet().stream().findFirst()
                .orElse(PlanetType.BARREN.typeId())), PICTURE));
        filling = true;
        try {
            spotsModel.setRows(option.spots().stream().map(spot -> new PlanetTemplateSpotsTableModel.Row(spot,
                    spot.work().template().heads(), shown.builder().commandCenter())).toList());
            TableStyler.packColumns(spotsTable);
            select(before);
        } finally {
            filling = false;
        }
        spotsHint.say(shown.hasPlace() ? "No planet there is of the right type.\n" + needs()
                : "Choose a constellation or a system above to see on which planets it fits.\n" + needs());
        spotsNote.setText(option.spots().isEmpty() ? " " : "Fits on " + option.fitting() + " of "
                + PlanetText.counted(option.spots().size(), "suitable planet", "suitable planets"));
        showSpot();
        showOnly(scroll);
    }

    private String needs() {
        List<PlanetType> types = Arrays.stream(PlanetType.values()).filter(shown.option().work()::suits).toList();
        return types.isEmpty() ? "No planet has all the raw resources it extracts."
                : types.size() == PlanetType.values().length ? "Any planet will do."
                : "It needs one of these: " + PlanetText.types(types) + ".";
    }

    private void select(Spot before) {
        for (int row = 0; row < spotsTable.getRowCount(); row++) {
            Spot spot = spotsModel.shownAt(spotsTable, row).spot();
            if (before == null ? spot.fits() : spot.planet().equals(before.planet())) {
                spotsTable.setRowSelectionInterval(row, row);
                return;
            }
        }
    }

    private Spot spot() {
        PlanetTemplateSpotsTableModel.Row row = spotsModel.shownAt(spotsTable, spotsTable.getSelectedRow());
        return row == null ? null : row.spot();
    }

    private Stored fitted(Spot spot) {
        return PlanetTemplateService.fitted(shown.option().file(), spot, shown.builder());
    }

    private void showSpot() {
        if (shown == null) {
            return;
        }
        Spot spot = spot();
        PlanetTemplateWork work = shown.option().workOn(spot);
        name.setText(shown.option().nameOn(spot));
        name.setToolTipText(name.getText());
        String parts = PlanetTemplateText.buildings(work);
        buildings.setText(parts);
        PlanetTemplateLinks links = PlanetTemplateLinks.of(shown.option(), spot);
        buildings.setToolTipText(parts + ", " + PlanetTemplateText.madeFor(work.template()) + "\nThe links take "
                + PlanetTemplateText.loads(links.cpu(), links.power()));
        drawing.show(work, links, shown.chains());
        if (shown.option().isOwn()) {
            saveButton.setText("Save in EVE's Folder");
            saveButton.setEnabled(true);
            saveButton.setToolTipText("Save it as \"" + name.getText() + "\" in EVE's template folder, where EVE lists "
                    + "it with your own");
        } else {
            offerFitted(spot);
        }
        figures.show(figures(shown, spot));
        Column lines = new Column();
        notes(shown, spot).forEach(note -> lines.stack(note, 3));
        notes.removeAll();
        notes.add(lines, BorderLayout.CENTER);
        notes.revalidate();
        notes.repaint();
    }

    private void offerFitted(Spot spot) {
        boolean canSave = spot != null && spot.fits()
                && !PlanetTemplateService.isReadyFor(shown.option().file(), spot, shown.builder());
        saveButton.setText("Save a Fitted Copy");
        saveButton.setEnabled(canSave);
        saveButton.setToolTipText(canSave ? "Save it also as \"" + fitted(spot).name() + "\", which fits " + spot.name()
                + " and the command center of " + shown.builder().name()
                : spot == null ? "Choose a planet below to see whether it needs changes"
                : spot.fits() ? "It fits " + spot.name() + " as it is"
                : "It doesn't fit " + spot.name() + ", even with fewer extractor heads");
    }

    static List<Figure> figures(Shown shown, Spot spot) {
        PlanetTemplateOption option = shown.option();
        Flow most = option.workOn(spot).most();
        List<Figure> figures = new ArrayList<>();
        String made = PlanetText.names(shown.chains(), most.takenAway().keySet());
        String atMost = PlanetTemplateText.perDay(most.takenAway());
        String here = spot == null ? atMost
                : PlanetTemplateText.amounts(spot.flow().takenAway(), spot.perDay(1));
        figures.add(new Figure(most.takenAway().size() == 1 ? made + " a day" : "Makes a day",
                here.isEmpty() ? "-" : here, here.equals(atMost) ? "all its factories working"
                : "of " + atMost + " at most", (made.isEmpty() ? "Nothing leaves this colony" : made)
                + (most.brought().isEmpty() ? "" : "\nTakes " + PlanetTemplateText.list(most.brought(),
                PlanetPlan.HOURS_PER_DAY, shown.chains()) + " a day")));
        figures.add(profit(shown, spot));
        double hours = (spot == null ? most : spot.flow()).hours();
        boolean tooShort = hours < hoursBetweenVisits(shown);
        figures.add(new Figure("Runs for", hours == Double.POSITIVE_INFINITY ? "-" : PlanetTemplateText.lasts(hours),
                "without a visit", "How long until its launchpads are empty or full.\nYou visit every "
                + PlanetText.days(shown.setup().visitDays()) + ", as set in the Planner",
                tooShort ? UiColors.warning() : null));
        if (spot != null) {
            figures.add(new Figure("Set-up cost", Figures.isk(spot.money().setup()), "command center of level "
                    + PlanetTemplateText.level(shown.builder().commandCenter()),
                    "The command center, its upgrades and the buildings"));
        }
        return figures;
    }

    private static Figure profit(Shown shown, Spot spot) {
        if (spot == null) {
            return new Figure("ISK a day", "-", shown.hasPlace() ? "no planet chosen" : "choose where first",
                    "What it brings depends on the planet: the customs taxes and how much is extracted there");
        }
        Double profit = spot.money().profit();
        if (profit == null) {
            return new Figure("ISK a day", "-", "without a price", "The market of the Planner has no price for all of "
                    + "it");
        }
        String toolTip = "Sold for " + Figures.isk(spot.money().sales()) + " a day\nBought for "
                + Figures.isk(spot.money().purchases()) + "\nCustoms taxes " + Figures.isk(spot.money().customs())
                + "\nWith the market and the prices chosen in the Planner";
        return spot.doubt() == null ? new Figure("ISK a day", Figures.isk(profit), "on " + spot.name(), toolTip,
                profit >= 0 ? TableStyler.gainColor() : TableStyler.lossColor())
                : new Figure("ISK a day", Figures.isk(profit), "more than the market takes", spot.doubt() + "\n"
                + toolTip, UiColors.muted());
    }

    private static double hoursBetweenVisits(Shown shown) {
        return shown.setup().visitDays() * PlanetPlan.HOURS_PER_DAY;
    }

    static List<JLabel> notes(Shown shown, Spot spot) {
        PlanetTemplateOption option = shown.option();
        List<JLabel> notes = new ArrayList<>();
        PlanetTemplateWork work = option.workOn(spot);
        work.problems().forEach(problem ->
                notes.add(warning(PlanetTemplateText.describe(problem, shown.chains()))));
        double hours = (spot == null ? work.most() : spot.flow()).hours();
        double between = hoursBetweenVisits(shown);
        if (hours < between) {
            notes.add(warning("Stands still for " + PlanetTemplateText.lasts(between - hours) + " when you visit every "
                    + PlanetText.days(shown.setup().visitDays())));
        }
        CommandCenter builders = shown.builder().commandCenter();
        int level = work.template().commandCenterLevel();
        if (level > builders.level()) {
            notes.add(warning("Saved for a command center of level " + PlanetTemplateText.level(
                    CommandCenter.level(level)) + ", and " + shown.builder().name() + " has level "
                    + PlanetTemplateText.level(builders)));
        }
        if (spot != null && work.extracts()) {
            double share = share(spot.flow(), work.most());
            if (share > 0 && share < ENOUGH) {
                notes.add(note("On " + spot.name() + " the extractors bring enough for about "
                        + Math.round(share * 100) + "% of what the factories can take"));
            }
        }
        if (option.isOwn() && spot == null) {
            notes.add(note("Made for planets of up to " + PlanetText.units(option.madeFor().radiusKm())
                    + " km. Choose where above to have it made for a planet there"));
        }
        if (option.isOwn()) {
            sharing(work).ifPresent(notes::add);
        }
        if (work.extracts()) {
            notes.add(note("In EVE, place the extractor heads yourself, then make the route from each extractor to "
                    + "its storage"));
        }
        return notes;
    }

    static Optional<JLabel> sharing(PlanetTemplateWork work) {
        int stores = work.counts().getOrDefault(PlanetBuilding.LAUNCHPAD, 0)
                + work.counts().getOrDefault(PlanetBuilding.STORAGE, 0);
        return work.extracts() || work.factories().isEmpty() || stores < 2 ? Optional.empty()
                : Optional.of(note("Share what you bring between " + PlanetTemplateText.stores(work)
                + ": each one feeds the factories around it"));
    }

    private static double share(Flow flow, Flow most) {
        return most.takenAway().entrySet().stream()
                .mapToDouble(item -> flow.takenAway().getOrDefault(item.getKey(), 0.0) / item.getValue())
                .max().orElse(1);
    }

    static JLabel warning(String text) {
        return line(text, "triangle-exclamation", UiColors::warning);
    }

    static JLabel note(String text) {
        return muted(line(text, "circle-info", UiColors::muted));
    }

    private static JLabel line(String text, String icon, Supplier<Color> color) {
        JLabel label = clipped(Text.neverHtml(text));
        label.setIcon(FontAwesome.icon(icon, color, NOTE_ICON));
        label.setToolTipText(label.getText());
        return label;
    }
}
