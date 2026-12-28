package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.OreKind;
import com.evefarm.model.OrePlace.Empire;
import com.evefarm.model.OrePlace.Space;
import com.evefarm.service.OreValues;
import com.evefarm.service.OreValues.Choice;
import com.evefarm.service.OreValues.Row;
import com.evefarm.service.OreValues.Terms;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;

import javax.swing.Box;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;

final class OreValuesPanel extends TabPanel {

    private static final String ANY_EMPIRE = "Any empire";
    private static final double DEFAULT_AMOUNT = 10_000;
    private static final Map<OreKind, Double> DEFAULT_SPEEDS =
            Map.of(OreKind.ORE, 1_000.0, OreKind.ICE, 2_000.0, OreKind.MOON, 1_000.0, OreKind.GAS, 100.0);

    private final AppContext appContext;
    private final SettingsDao settings;
    private final OreMarket market;
    private final OreTermsBar bar;
    private final JSpinner amountSpinner =
            new JSpinner(new SpinnerNumberModel(DEFAULT_AMOUNT, 1.0, 1e12, 1_000.0));
    private final JSpinner speedSpinner = new JSpinner(new SpinnerNumberModel(1_000.0, 0.0, 1e9, 10.0));
    private final Map<Space, JCheckBox> spaceBoxes = new EnumMap<>(Space.class);
    private final JComboBox<Object> empireCombo = new JComboBox<>();
    private final JCheckBox improvedBox = new JCheckBox("Improved grades");
    private final List<JComponent> miningParts = new ArrayList<>();
    private final JTabbedPane tabs = new JTabbedPane();
    private final List<OreValuesTab> pages = new ArrayList<>();
    private final GasReactionsTab reactions;
    private String oreStatus = " ";
    private String reactionStatus = " ";
    private volatile OreMarket.Loaded loaded = OreMarket.Loaded.NOTHING;
    private volatile Choices choices;
    private MarketPlace asked;
    private boolean filling;

    private record Choices(PriceTerms.Terms terms, double amount, Map<OreKind, Double> speeds, Choice ores) {
    }

    OreValuesPanel(AppContext appContext, IntConsumer openHistory) {
        super(new BorderLayout());
        this.appContext = appContext;
        this.settings = appContext.settingsDao;
        this.bar = new OreTermsBar(appContext.settingsDao, appContext.characterService, appContext.refiningService,
                this::load, this::changed, this::refiningChanged);
        this.market = OreMarket.ofOres(appContext, this::show, text -> {
            oreStatus = text;
            showStatus();
        });
        for (Space space : Space.values()) {
            spaceBoxes.put(space, new JCheckBox(space.toString()));
        }
        empireCombo.addItem(ANY_EMPIRE);
        for (Empire empire : Empire.values()) {
            empireCombo.addItem(empire);
        }
        readChoices();
        for (OreKind kind : OreKind.values()) {
            OreValuesTab page = new OreValuesTab(appContext.tableServices, kind, () -> lines(kind), openHistory);
            pages.add(page);
            tabs.addTab(title(kind), null, page, toolTip(kind));
        }
        reactions = new GasReactionsTab(appContext, from -> terms(from, 0), text -> {
            reactionStatus = text;
            showStatus();
        }, openHistory);
        tabs.addTab("Gas reactions", null, reactions, "What gas brings when you use it in reactions instead of "
                + "selling it");
        tabs.setSelectedIndex(Math.clamp(settings.getInt(SettingsDao.ORE_TAB, 0), 0, tabs.getTabCount() - 1));
        buildUi();
        showControls();
        listen();
    }

    private static String title(OreKind kind) {
        return kind == OreKind.MOON ? "Moon ore" : kind.toString();
    }

    private static String toolTip(OreKind kind) {
        return switch (kind) {
            case ORE -> "What the ore of belts and anomalies is worth";
            case ICE -> "What the ice of ice belts is worth";
            case MOON -> "What the ore of moon chunks is worth";
            case GAS -> "What the gas of clouds is worth. It isn't refined: it is sold, or used in reactions";
        };
    }

    private void readChoices() {
        filling = true;
        try {
            amountSpinner.setValue(Math.clamp(settings.getDouble(SettingsDao.ORE_AMOUNT, DEFAULT_AMOUNT), 1, 1e12));
            Set<Space> spaces = savedSpaces();
            spaceBoxes.forEach((space, box) -> box.setSelected(spaces.contains(space)));
            settings.getEnum(SettingsDao.ORE_EMPIRE, Empire.class).ifPresent(empireCombo::setSelectedItem);
            improvedBox.setSelected("true".equals(settings.getOrDefault(SettingsDao.ORE_IMPROVED, "")));
        } finally {
            filling = false;
        }
        choices = choices();
    }

    private Set<Space> savedSpaces() {
        String saved = settings.getOrDefault(SettingsDao.ORE_SPACES, "");
        return saved.isBlank() ? EnumSet.allOf(Space.class) : Arrays.stream(saved.split(","))
                .flatMap(name -> Arrays.stream(Space.values()).filter(space -> space.name().equals(name)))
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Space.class)));
    }

    private void buildUi() {
        amountSpinner.setToolTipText("The amounts and the values below are for this much, as it is mined");
        Inputs.amount(amountSpinner, "m3");
        ComboSizing.fix(amountSpinner, 120);
        speedSpinner.setToolTipText("How much you mine a minute, for ISK/h. Each tab has its own");
        Inputs.amount(speedSpinner, "m3/min");
        ComboSizing.fix(speedSpinner, 120);
        ComboSizing.options(empireCombo);
        empireCombo.setToolTipText("Show only what is found near this empire");
        improvedBox.setToolTipText("Also show the richer versions: the II-, III- and IV-Grades, and the Replete and "
                + "Glowing moon ores");
        JPanel spaces = WrapFlowLayout.group(UiColors.mutedLabel("Found in"));
        spaceBoxes.forEach((space, box) -> {
            box.setToolTipText("Show what is found in " + space.toString().toLowerCase(Locale.ROOT));
            spaces.add(box);
        });
        spaces.add(empireCombo);
        spaces.add(Box.createHorizontalStrut(4));

        bar.addPart(OreTermsBar.part("Amount", amountSpinner));
        bar.addPart(ofMining(OreTermsBar.part("Mining", speedSpinner)));
        bar.addFeesHere();
        bar.addPartBelow(ofMining(spaces));
        bar.addPartBelow(ofMining(WrapFlowLayout.group(improvedBox)));
        add(bar, BorderLayout.NORTH);
        TabBox.ofPage(tabs);
        add(tabs, BorderLayout.CENTER);
    }

    private JComponent ofMining(JComponent part) {
        miningParts.add(part);
        return part;
    }

    private void listen() {
        amountSpinner.addChangeListener(e -> changed());
        speedSpinner.addChangeListener(e -> changed());
        spaceBoxes.values().forEach(box -> box.addActionListener(e -> changed()));
        empireCombo.addActionListener(e -> changed());
        improvedBox.addActionListener(e -> changed());
        tabs.addChangeListener(e -> {
            settings.set(SettingsDao.ORE_TAB, String.valueOf(tabs.getSelectedIndex()));
            showControls();
            if (isReacting()) {
                reactions.open(bar.place());
            } else if (!bar.place().equals(asked)) {
                load(false);
            }
        });
    }

    @Override
    void onFirstShown() {
        onShown();
    }

    @Override
    void onShown() {
        bar.reload();
        choices = choices();
        load(false);
    }

    @Override
    void refreshCharacterFilter() {
        if (!loaded.isEmpty()) {
            load(false);
        }
    }

    private void load(boolean again) {
        if (isReacting()) {
            reactions.load(bar.place(), again);
        } else {
            asked = bar.place();
            market.load(asked, again);
        }
    }

    private void refiningChanged() {
        if (!loaded.isEmpty()) {
            show(loaded.with(appContext.refiningService.refining()));
        }
    }

    private void show(OreMarket.Loaded newlyLoaded) {
        loaded = newlyLoaded;
        bar.show(newlyLoaded.refining());
        reload();
    }

    private void reload() {
        pages.forEach(page -> page.reload(loaded.prices(), choices.terms().price(),
                loaded.isEmpty() ? "The ores couldn't be read from EVE's data - see the log."
                        : "Nothing is found where you chose above."));
    }

    private boolean isReacting() {
        return tabs.getSelectedComponent() == reactions;
    }

    private void showStatus() {
        bar.say(isReacting() ? reactionStatus : oreStatus);
    }

    private OreKind shownKind() {
        return isReacting() ? OreKind.GAS : pages.get(tabs.getSelectedIndex()).kind();
    }

    private double speed(OreKind kind) {
        return Math.clamp(settings.getDouble(SettingsDao.ORE_SPEED + kind.name(), DEFAULT_SPEEDS.get(kind)), 0, 1e9);
    }

    private void showControls() {
        miningParts.forEach(part -> part.setVisible(!isReacting()));
        bar.showRefining(!isReacting());
        improvedBox.setVisible(shownKind() != OreKind.GAS);
        showStatus();
        filling = true;
        try {
            speedSpinner.setValue(speed(shownKind()));
        } finally {
            filling = false;
        }
    }

    private void changed() {
        if (filling) {
            return;
        }
        settings.set(SettingsDao.ORE_SPEED + shownKind().name(), String.valueOf(number(speedSpinner)));
        choices = choices();
        settings.set(SettingsDao.ORE_AMOUNT, String.valueOf(choices.amount()));
        settings.set(SettingsDao.ORE_SPACES, choices.ores().spaces().stream().map(Enum::name)
                .collect(Collectors.joining(",")));
        settings.set(SettingsDao.ORE_EMPIRE, choices.ores().empire() == null ? "" : choices.ores().empire().name());
        settings.set(SettingsDao.ORE_IMPROVED, String.valueOf(choices.ores().improved()));
        if (!loaded.isEmpty()) {
            reload();
        }
        reactions.reload();
    }

    private Choices choices() {
        Set<Space> spaces = EnumSet.noneOf(Space.class);
        spaceBoxes.forEach((space, box) -> {
            if (box.isSelected()) {
                spaces.add(space);
            }
        });
        Map<OreKind, Double> speeds = new EnumMap<>(OreKind.class);
        for (OreKind kind : OreKind.values()) {
            speeds.put(kind, speed(kind));
        }
        return new Choices(bar.terms(), number(amountSpinner), speeds, new Choice(spaces,
                empireCombo.getSelectedItem() instanceof Empire empire ? empire : null, improvedBox.isSelected()));
    }

    private static double number(JSpinner spinner) {
        return ((Number) spinner.getValue()).doubleValue();
    }

    private Terms terms(OreMarket.Loaded from, double speed) {
        Choices chosen = choices;
        return new Terms(chosen.terms().price(), chosen.amount(), speed, chosen.terms().fees(from.fees()));
    }

    private List<OreValueLine> lines(OreKind kind) {
        OreMarket.Loaded from = loaded;
        Choices chosen = choices;
        Terms terms = terms(from, chosen.speeds().get(kind));
        List<Row> rows = OreValues.chosen(from.catalog().ores().values(), kind, chosen.ores()).stream()
                .map(ore -> OreValues.row(ore, from.catalog(), from.prices(), from.refining(), terms))
                .toList();
        return OreValueLine.of(rows, from.catalog(), from.prices(), chosen.terms().price());
    }
}
