package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.StarMap.Kind;
import com.evefarm.model.StarMap.Place;
import com.evefarm.service.PlanetAnalysis.Selling;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetPlaces;
import com.evefarm.service.PlanetPlaces.Constellation;
import com.evefarm.service.PlanetPlan;
import com.evefarm.service.PlanetPlanService;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.PlanetsThere;
import com.evefarm.service.TableServices;
import com.evefarm.ui.ConstellationsTableModel.Row;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.InlineCompletion;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Sizes;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Window;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Collectors;

final class ConstellationsDialog extends JDialog {

    private static final String USUAL_FROM = "Jita";
    private static final String EVERYWHERE = "Everywhere";
    private static final int SUGGESTIONS = 12;
    private static final int FIELD_WIDTH = 170;
    private static final Comparator<Row> BEST_FIRST = Comparator
            .comparing(Row::profit, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(row -> row.plan() == null ? 0 : -row.plan().perHour())
            .thenComparing(Row::jumps, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(row -> row.constellation().place().name());

    private final transient SettingsDao settings;
    private final transient PlanetPlanService service;
    private final transient PlanetPlaces places;
    private final transient PlanetChains chains;
    private final Integer productId;
    private final transient Consumer<Place> onChosen;
    private final ConstellationsTableModel model;
    private final JTable table = new WideTable();
    private final JTextField fromField = new JTextField();
    private final JComboBox<Object> spaceCombo = new JComboBox<>(new Object[]{EVERYWHERE, Space.HIGH, Space.LOW,
            Space.NULL, Space.POCHVEN});
    private final JLabel status = new ClippedLabel();
    private final transient DataTablePanelSupport<Row> support;
    private final AtomicInteger planGeneration = new AtomicInteger();
    private transient volatile Map<Long, PlanetPlan> plans = Map.of();
    private volatile String from;
    private volatile Space space;

    ConstellationsDialog(Window owner, TableServices tableServices, SettingsDao settings,
                         PlanetPlanService planetPlanService, Situation situation, PlanetPlanSetup setup,
                         Selling selling, Consumer<Place> onChosen) {
        super(owner, "Constellations", ModalityType.APPLICATION_MODAL);
        this.settings = settings;
        this.service = planetPlanService;
        this.places = service.places();
        this.chains = situation.chains();
        this.productId = setup.productId();
        this.onChosen = onChosen;
        String product = productId == null ? null : chains.name(productId);
        model = new ConstellationsTableModel(product);
        from = settings.getOrDefault(SettingsDao.PLANET_JUMPS_FROM, USUAL_FROM);
        space = settings.getEnum(SettingsDao.PLANET_SPACE, Space.class).orElse(null);

        JPanel filterBarContainer = new JPanel();
        JLabel countLabel = new JLabel(" ");
        JPanel list = new JPanel();
        FilteredTable.layOut(list, filterBarContainer, new JScrollPane(table), countLabel);
        support = new DataTablePanelSupport<>(tableServices, productId == null ? "constellations"
                : "constellationsFor", model, table, filterBarContainer, countLabel, "constellation", this::rows);
        support.setEmptyText("The map of New Eden couldn't be read from EVE's data - see the log.");
        support.init();
        Clicks.twice(table, point -> model.shownAt(table, table.rowAtPoint(point)), this::choose);

        fromField.setText(from);
        fromField.setToolTipText("Count the jumps from this system");
        ComboSizing.fix(fromField, FIELD_WIDTH);
        SuggestionPopup.install(fromField, InlineCompletion.Use.KNOWN_NAME, text -> places.suggest(text, SUGGESTIONS)
                .stream().filter(place -> place.kind() == Kind.SYSTEM).toList(), Place::name, Place::detail);
        fromField.addActionListener(e -> {
            from = fromField.getText().strip();
            settings.set(SettingsDao.PLANET_JUMPS_FROM, from);
            support.reload();
        });
        spaceCombo.setSelectedItem(space == null ? EVERYWHERE : space);
        ComboSizing.options(spaceCombo);
        spaceCombo.setToolTipText("Only list the constellations with systems there");
        spaceCombo.addActionListener(e -> {
            space = spaceCombo.getSelectedItem() instanceof Space chosen ? chosen : null;
            settings.set(SettingsDao.PLANET_SPACE, space == null ? "" : space.name());
            support.reload();
        });
        status.setForeground(UiColors.muted());
        JPanel below = new JPanel(Layouts.border(16, 0));
        below.add(Rows.of(6, UiColors.mutedLabel("Jumps from"), fromField, UiColors.mutedLabel("Show"), spaceCombo),
                BorderLayout.WEST);
        below.add(status, BorderLayout.CENTER);
        JPanel content = new JPanel(new BorderLayout());
        content.add(list, BorderLayout.CENTER);
        content.add(below, BorderLayout.SOUTH);

        JButton chooseButton = new JButton("Choose");
        chooseButton.setEnabled(false);
        chooseButton.addActionListener(e -> choose(selected()));
        table.getSelectionModel().addListSelectionListener(e -> chooseButton.setEnabled(selected() != null));
        Dialogs.fill(this, content, Dialogs.confirming(this, chooseButton, Dialogs.cancel(this)));
        Sizes.prefer(this, 980, 600);
        pack();
        setLocationRelativeTo(owner);
        if (productId != null) {
            compare(situation, setup, selling, product);
        }
    }

    private void compare(Situation situation, PlanetPlanSetup setup, Selling selling, String product) {
        status.setText("Working out how much " + product + " each of them could make...");
        BackgroundLoader.load(planGeneration, () -> service.everywhere(situation, setup, selling), found -> {
            plans = found;
            status.setText("With your characters, visiting every " + PlanetText.counted(setup.visitDays(), "day",
                    "days") + ".");
            support.reload();
        }, "what each constellation can make", failure -> status.setText("Couldn't work out what they can make - "
                + "see the log."));
    }

    private Row selected() {
        return model.shownAt(table, table.getSelectedRow());
    }

    private void choose(Row row) {
        if (row != null) {
            dispose();
            onChosen.accept(row.constellation().place());
        }
    }

    private List<Row> rows() {
        Map<Long, Integer> jumps = places.suggest(from, 1).stream().filter(place -> place.kind() == Kind.SYSTEM)
                .findFirst().map(place -> places.jumpsFrom(place.id())).orElse(Map.of());
        Map<Long, PlanetPlan> known = plans;
        Space wantedSpace = space;
        Set<Integer> wanted = productId == null
                ? chains.items(PlanetTier.RAW).stream().map(raw -> raw.typeId()).collect(Collectors.toSet())
                : chains.raws(productId);
        return places.constellations().stream().filter(constellation -> wantedSpace == null
                || constellation.systems().stream().anyMatch(system -> system.space() == wantedSpace)
        ).map(constellation -> new Row(constellation,
                constellation.systems().stream().map(system -> jumps.get(system.id())).filter(Objects::nonNull)
                        .min(Comparator.naturalOrder()).orElse(null), notThere(constellation, wanted),
                known.get(constellation.place().id()))).sorted(BEST_FIRST).toList();
    }

    private String notThere(Constellation constellation, Set<Integer> wanted) {
        PlanetsThere there = PlanetsThere.in(constellation.systems());
        return PlanetText.names(chains, wanted.stream().filter(raw -> !there.has(raw)).toList());
    }
}
