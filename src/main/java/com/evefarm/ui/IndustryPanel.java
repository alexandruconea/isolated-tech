package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.BlueprintChoice;
import com.evefarm.model.BlueprintRow;
import com.evefarm.model.CharacterRole;
import com.evefarm.model.EveCharacter;
import com.evefarm.service.BlueprintService;
import com.evefarm.service.BuildPlanner;
import com.evefarm.service.IndustryCalculator;
import com.evefarm.service.IndustryCalculator.Invention;
import com.evefarm.service.IndustryService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.util.DateUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class IndustryPanel extends TabPanel {

    private static final Logger LOG = Logger.getLogger(IndustryPanel.class.getName());
    private static final int BLUEPRINT_SIZE = 40;
    private static final int CALCULATE_AFTER_MILLIS = 400;

    private final AppContext appContext;
    private final IndustryFacilityForm facility;
    private final IndustryProductionTabs production;
    private final JLabel blueprintLabel = new JLabel("No blueprint chosen");
    private final JButton chooseButton = new JButton("Choose...");
    private final CharacterCombo characterCombo;
    private final JSpinner runsSpinner = Inputs.whole(new SpinnerNumberModel(1, 1, 1_000_000, 1));
    private final JSpinner meSpinner = Inputs.whole(new SpinnerNumberModel(0, 0, IndustryCalculator.MAX_ME, 1));
    private final JSpinner teSpinner = Inputs.whole(new SpinnerNumberModel(0, 0, IndustryCalculator.MAX_TE, 2));
    private final JCheckBox inventionCheck = new JCheckBox("Include invention", true);
    private final JComboBox<BuildPlanner.Mode> buildCombo = new JComboBox<>(BuildPlanner.Mode.values());
    private final JComboBox<IndustryService.Stock> stockCombo = new JComboBox<>(IndustryService.Stock.values());
    private final JLabel ownedLabel = UiColors.mutedLabel(" ");
    private final JLabel hintLabel = new JLabel(" ");
    private final IndustryResultCard resultCard = new IndustryResultCard();
    private final Timer recalculation;
    private final AtomicInteger generation = new AtomicInteger();

    private BlueprintChoice blueprint;
    private int ownMe;
    private int ownTe;
    private Optional<BlueprintRow> owned = Optional.empty();
    private boolean catalogLoading;
    private boolean loading;

    public IndustryPanel(AppContext appContext) {
        this(appContext, CALCULATE_AFTER_MILLIS);
    }

    IndustryPanel(AppContext appContext, int calculateAfterMillis) {
        this.appContext = appContext;
        recalculation = new Timer(calculateAfterMillis, e -> calculate());
        characterCombo = new CharacterCombo(appContext.characterService);
        facility = new IndustryFacilityForm(appContext.settingsDao, appContext.industryCatalogService,
                this::changed);
        production = new IndustryProductionTabs(appContext.tableServices, appContext.settingsDao,
                appContext.tradeHubService, this::changed, this::showOption, this::hint);
        buildUi();
        postInit();
    }

    private void postInit() {
        recalculation.setRepeats(false);
        SettingsDao settings = appContext.settingsDao;
        settings.getEnum(SettingsDao.INDUSTRY_STOCK, IndustryService.Stock.class)
                .ifPresent(stockCombo::setSelectedItem);
        buildCombo.setSelectedItem(settings.getEnum(SettingsDao.INDUSTRY_BUILD_COMPONENTS, BuildPlanner.Mode.class)
                .orElse("false".equals(settings.getOrDefault(SettingsDao.INDUSTRY_BUILD_COMPONENTS, ""))
                        ? BuildPlanner.Mode.BUY : BuildPlanner.Mode.CHEAPER));

        chooseButton.addActionListener(e -> chooseBlueprint());
        characterCombo.addActionListener(e -> changed());
        meSpinner.addChangeListener(e -> {
            if (!loading) {
                ownMe = (Integer) meSpinner.getValue();
            }
        });
        teSpinner.addChangeListener(e -> {
            if (!loading) {
                ownTe = (Integer) teSpinner.getValue();
            }
        });
        for (JSpinner spinner : List.of(runsSpinner, meSpinner, teSpinner)) {
            spinner.addChangeListener(e -> changed());
        }
        inventionCheck.addActionListener(e -> changed());
        buildCombo.addActionListener(e -> {
            production.forgetBuildChoices();
            changed();
        });
        stockCombo.addActionListener(e -> changed());
        reloadCharacters(true);
    }

    @Override
    void onFirstShown() {
        onShown();
    }

    @Override
    public void onShown() {
        reloadCharacters(false);
        loadCatalog();
    }

    @Override
    void onDataUpdated(boolean selected) {
    }

    @Override
    public void refreshCharacterFilter() {
        reloadCharacters(true);
        changed();
    }

    private void reloadCharacters(boolean selectIndustryCharacter) {
        loading = true;
        try {
            if (selectIndustryCharacter) {
                characterCombo.reload(appContext.characterService.characterFor(CharacterRole.INDUSTRY)
                        .map(EveCharacter::characterName).orElse(null));
            } else {
                characterCombo.reload(false);
            }
        } finally {
            loading = false;
        }
    }

    private void loadCatalog() {
        if (catalogLoading) {
            return;
        }
        catalogLoading = true;
        chooseButton.setEnabled(false);
        boolean downloading = appContext.industryCatalogService.isStale();
        if (downloading) {
            hint("Downloading EVE's blueprint and solar system data (about 4 MB, once a month)...");
        }
        new SwingWorker<List<BlueprintChoice>, Void>() {
            @Override
            protected List<BlueprintChoice> doInBackground() {
                appContext.industryCatalogService.refreshIfStale();
                appContext.industryCatalogService.solarSystems();
                return appContext.industryCatalogService.manufacturingChoices();
            }

            @Override
            protected void done() {
                catalogLoading = false;
                chooseButton.setEnabled(true);
                try {
                    List<BlueprintChoice> choices = get();
                    if (downloading) {
                        oldDataNote().ifPresentOrElse(IndustryPanel.this::warn, () -> hint(" "));
                    }
                    if (blueprint == null) {
                        restoreBlueprint(choices);
                    }
                } catch (Exception e) {
                    LOG.log(Level.WARNING, "Failed to load the industry data", e);
                    warn("Couldn't download EVE's blueprint data - see the log. It is tried again when "
                            + "you open this tab.");
                }
            }
        }.execute();
    }

    private Optional<String> oldDataNote() {
        return appContext.industryCatalogService.oldDataFrom().map(from -> "EVE's newest blueprint data couldn't be "
                + "downloaded - using the one from " + DateUtil.format(from) + ".");
    }

    private void restoreBlueprint(List<BlueprintChoice> choices) {
        String saved = appContext.settingsDao.getOrDefault(SettingsDao.INDUSTRY_BLUEPRINT, "");
        choices.stream().filter(choice -> String.valueOf(choice.blueprintId()).equals(saved)).findFirst()
                .ifPresent(this::setBlueprint);
    }

    private void chooseBlueprint() {
        BlueprintChoice choice = new BlueprintChooserDialog(SwingUtilities.getWindowAncestor(this),
                appContext.itemIconService,
                appContext.industryCatalogService.manufacturingChoices()).choose();
        if (choice != null) {
            setBlueprint(choice);
            appContext.settingsDao.set(SettingsDao.INDUSTRY_BLUEPRINT, String.valueOf(choice.blueprintId()));
        }
    }

    private void setBlueprint(BlueprintChoice choice) {
        blueprint = choice;
        production.forgetBuildChoices();
        blueprintLabel.setText(choice.productName());
        blueprintLabel.setIcon(appContext.itemIconService.liveImage(EveImage.blueprint(choice.blueprintId(), false),
                BLUEPRINT_SIZE));
        changed();
        loadOwned(choice);
    }

    private void loadOwned(BlueprintChoice choice) {
        owned = Optional.empty();
        ownedLabel.setText(" ");
        ownedLabel.setToolTipText(null);
        BackgroundLoader.load(() -> {
            List<BlueprintRow> rows = new ArrayList<>(appContext.blueprintService.getBlueprintRows());
            rows.addAll(appContext.corporationService.blueprintRows());
            return BlueprintService.best(choice.blueprintId(), rows);
        }, best -> {
            if (blueprint != choice) {
                return;
            }
            owned = best;
            best.ifPresent(row -> {
                ownMe = row.materialEfficiency();
                ownTe = row.timeEfficiency();
                changed();
            });
            showOwned();
        }, "your blueprints", failure -> ownedLabel.setText(" "));
    }

    private void showOwned() {
        if (owned.isEmpty()) {
            ownedLabel.setText(blueprint == null ? " "
                    : "Not among your blueprints or your corporations' - type its ME and TE");
            ownedLabel.setToolTipText(null);
            return;
        }
        BlueprintRow row = owned.get();
        String text = BlueprintService.ownedText(row);
        ownedLabel.setText(text);
        ownedLabel.setToolTipText("The best blueprint of yours or your corporations': " + text + ". It is in "
                + row.locationName() + (row.locationFlag() == null ? "" : ", " + row.locationFlag()));
    }

    private void changed() {
        if (!loading) {
            recalculation.restart();
        }
    }

    private IndustryService.Settings settings() {
        return settings(blueprint.blueprintId(), (Integer) runsSpinner.getValue(), ownMe, ownTe,
                inventionCheck.isSelected(), production.buildChoices(), stock());
    }

    IndustryService.Settings rankingSettings() {
        return settings(0, 1, 0, 0, false, Map.of(), IndustryService.Stock.NONE);
    }

    private IndustryService.Settings settings(int blueprintId, int runs, int me, int te, boolean invention,
                                              Map<Integer, Boolean> buildChoices, IndustryService.Stock stock) {
        EveCharacter character = characterCombo.selectedCharacter();
        return new IndustryService.Settings(blueprintId, character == null ? null : character.characterId(), runs,
                me, te, invention, facility.systemName(), facility.structure(), facility.rigs(), facility.refinery(),
                facility.refineryRigs(), facility.tax(), facility.typedBrokerFee(), buildMode(),
                production.componentMe(), production.componentTe(), buildChoices, production.surplus(), stock);
    }

    void open(int blueprintTypeId, boolean invention, int me, int te) {
        appContext.industryCatalogService.manufacturingChoices().stream()
                .filter(choice -> choice.blueprintId() == blueprintTypeId)
                .findFirst()
                .ifPresent(choice -> {
                    loading = true;
                    try {
                        inventionCheck.setSelected(invention);
                        ownMe = me;
                        ownTe = te;
                    } finally {
                        loading = false;
                    }
                    setBlueprint(choice);
                    appContext.settingsDao.set(SettingsDao.INDUSTRY_BLUEPRINT, String.valueOf(choice.blueprintId()));
                });
    }

    private BuildPlanner.Mode buildMode() {
        return (BuildPlanner.Mode) buildCombo.getSelectedItem();
    }

    private IndustryService.Stock stock() {
        return (IndustryService.Stock) stockCombo.getSelectedItem();
    }

    private void saveSettings() {
        facility.save();
        production.save();
        appContext.settingsDao.set(SettingsDao.INDUSTRY_BUILD_COMPONENTS, buildMode().name());
        appContext.settingsDao.set(SettingsDao.INDUSTRY_STOCK, stock().name());
    }

    private void calculate() {
        saveSettings();
        if (blueprint == null) {
            return;
        }
        IndustryService.Settings settings = settings();
        hint("Calculating...");
        BackgroundLoader.load(generation, () -> appContext.industryService.calculate(settings),
                calculated -> showResult(calculated, settings.runs()), "the industry job",
                failure -> warn("Couldn't calculate: " + failure.getMessage()));
    }

    private void showResult(IndustryService.Result calculated, int runs) {
        List<String> notes = notes(calculated);
        if (notes.isEmpty()) {
            hint(" ");
        } else {
            warn(String.join("  ", notes));
        }
        showOwned();
        inventionCheck.setEnabled(calculated.inventable());
        facility.show(calculated);
        production.show(calculated, runs);
    }

    private List<String> notes(IndustryService.Result calculated) {
        List<String> notes = new ArrayList<>();
        IndustryService.SkillEffects skills = calculated.skills();
        if (skills.assumed()) {
            notes.add("Skills are assumed at level IV - run Update > Skills for this character's real skills.");
        }
        String missing = missingSkills(skills.canBuild(), skills.canInvent());
        if (missing != null) {
            notes.add(missing);
        }
        if (calculated.productPrice() <= 0) {
            notes.add("No market price for the product.");
        }
        if (calculated.invented() && owned.isPresent()) {
            notes.add(owned.get().ownerName() + " already has this blueprint - clear Include invention to build "
                    + "from it.");
        }
        if (buildMode() != BuildPlanner.Mode.BUY && !calculated.reactionsAllowed()) {
            notes.add("Reactions need low-sec or null-sec, so their products are bought.");
        }
        oldDataNote().ifPresent(notes::add);
        return notes;
    }

    private void showOption(IndustryService.Result calculated, IndustryService.Option option) {
        showEfficiency(option.invention());
        resultCard.show(calculated, option);
    }

    private void showEfficiency(Invention invention) {
        loading = true;
        try {
            meSpinner.setValue(invention == null ? ownMe : invention.me());
            teSpinner.setValue(invention == null ? ownTe : invention.te());
        } finally {
            loading = false;
        }
        String tip = invention == null ? null : String.format(Locale.US,
                "The invented copy has ME %d and TE %d, plus the decryptor's bonus. Clear Include invention to "
                        + "set your own.", IndustryCalculator.INVENTED_BASE_ME, IndustryCalculator.INVENTED_BASE_TE);
        for (JSpinner spinner : List.of(meSpinner, teSpinner)) {
            spinner.setEnabled(invention == null);
            spinner.setToolTipText(tip);
        }
    }

    private void buildUi() {
        setLayout(new BorderLayout());
        JPanel resultSection = new JPanel(new BorderLayout(0, 6));
        resultSection.add(Titles.section("Result"), BorderLayout.NORTH);
        resultSection.add(resultCard.component(), BorderLayout.CENTER);
        JPanel cards = new JPanel(new GridBagLayout());
        cards.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
        column(cards, blueprintForm().section("Blueprint"), 0, 0);
        column(cards, facility.section(), 1, 0);
        column(cards, resultSection, 2, 1);

        hintLabel.setBorder(BorderFactory.createEmptyBorder(8, 10, 2, 8));
        hintLabel.setIconTextGap(8);
        JPanel top = new JPanel(new BorderLayout());
        top.add(cards, BorderLayout.CENTER);
        top.add(hintLabel, BorderLayout.SOUTH);
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBorder(BorderFactory.createEmptyBorder(2, 8, 8, 8));
        bottom.add(production.tabs(), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        add(bottom, BorderLayout.CENTER);
    }

    private CardForm blueprintForm() {
        Titles.headline(blueprintLabel);
        blueprintLabel.putClientProperty("html.disable", Boolean.TRUE);
        blueprintLabel.setIconTextGap(10);
        ComboSizing.fix(runsSpinner, 90);
        inventionCheck.setOpaque(false);
        inventionCheck.setToolTipText("For Tech II blueprints: count the cost of inventing the blueprint copies");
        buildCombo.setToolTipText("Buy the components, make those that cost less to build than to buy, or build the "
                + "whole chain from the reactions to the finished item. Change any of them in the Build or buy tab");
        stockCombo.setToolTipText("Leave out what your characters already have: their assets as of the last update, "
                + "in the build system or anywhere. The Shopping list, Chain and To spend count it; the profit "
                + "doesn't, as those items are worth their price too");
        characterCombo.setToolTipText("Whose skills build and invent it. Choose your industry character in "
                + "Characters");

        JPanel blueprintHeader = new JPanel(new BorderLayout(12, 0));
        blueprintHeader.setOpaque(false);
        blueprintHeader.add(blueprintLabel, BorderLayout.CENTER);
        JPanel chooseHolder = new JPanel(new GridBagLayout());
        chooseHolder.setOpaque(false);
        chooseHolder.add(chooseButton);
        blueprintHeader.add(chooseHolder, BorderLayout.EAST);
        ComboSizing.input(meSpinner);
        ComboSizing.input(teSpinner);
        JPanel runsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        runsRow.setOpaque(false);
        runsRow.add(runsSpinner);
        runsRow.add(Box.createHorizontalStrut(14));
        runsRow.add(UiColors.mutedLabel("ME"));
        runsRow.add(Box.createHorizontalStrut(8));
        runsRow.add(meSpinner);
        runsRow.add(Box.createHorizontalStrut(14));
        runsRow.add(UiColors.mutedLabel("TE"));
        runsRow.add(Box.createHorizontalStrut(8));
        runsRow.add(teSpinner);
        ownedLabel.putClientProperty("html.disable", Boolean.TRUE);
        JPanel ownedRow = new JPanel(new BorderLayout()) {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(0, super.getPreferredSize().height);
            }
        };
        ownedRow.setOpaque(false);
        ownedRow.add(ownedLabel, BorderLayout.CENTER);

        CardForm form = new CardForm();
        int row = 0;
        form.place(blueprintHeader, 0, row++, 4);
        form.field("Character", characterCombo, row++, 3);
        form.place(UiColors.mutedLabel("Runs"), 0, row, 1);
        form.place(runsRow, 1, row++, 3);
        form.place(ownedRow, 1, row++, 3);
        form.place(inventionCheck, 0, row++, 4);
        form.field("Components", buildCombo, row++, 3);
        form.field("Stock", stockCombo, row, 3);
        return form;
    }

    static String missingSkills(boolean canBuild, boolean canInvent) {
        if (!canBuild && !canInvent) {
            return "This character lacks skills needed to build it and to invent it.";
        }
        if (!canBuild) {
            return "This character lacks a skill needed to build it.";
        }
        return canInvent ? null : "This character lacks a skill needed to invent it.";
    }

    private void hint(String text) {
        hintLabel.setIcon(null);
        hintLabel.setText(text);
    }

    private void warn(String text) {
        hintLabel.setIcon(Icons.WARNING);
        hintLabel.setText(text);
    }

    private static void column(JPanel cards, JComponent content, int column, double weight) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = column;
        c.weightx = weight;
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;
        c.anchor = GridBagConstraints.NORTHWEST;
        c.insets = new Insets(0, 0, 0, weight > 0 ? 0 : 14);
        cards.add(content, c);
    }
}
