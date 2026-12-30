package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.StarMap;
import com.evefarm.service.PlanetPlanService;
import com.evefarm.service.PlanetScheme;
import com.evefarm.service.PlanetScheme.Node;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.InlineCompletion;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.util.Completions;

import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;

final class PlanetSchemaPanel extends TabPanel {

    private static final int SUGGESTIONS = 12;
    private static final int FIND_WIDTH = 220;
    private static final String NO_DATA = "The planets and what is made on them couldn't be read from EVE's data - "
            + "see the log.";

    private final AppContext appContext;
    private final PlanetPlanService service;
    private final PlanetMarket market;
    private final PlanetPlaceField placeField;
    private final JTextField findField = new JTextField();
    private final JCheckBox dimBox = new JCheckBox("Dim what isn't there");
    private final JLabel status = new ClippedLabel();
    private final PlanetFacts facts;
    private final PlanetDiagram diagram;
    private final JScrollPane scroll;
    private final EmptyHint hint = EmptyHint.alone();
    private final AtomicInteger generation = new AtomicInteger();
    private PlanetMarket.Loaded loaded = PlanetMarket.Loaded.NOTHING;
    private PlanetPlanSetup setup;
    private Drawn drawn;

    private record Drawn(PlanetMarket.Loaded from, PlanetScheme scheme, PlanetNodeText.Around around) {
    }

    PlanetSchemaPanel(AppContext appContext, IntConsumer onPlan, IntConsumer onPriceHistory) {
        super(new BorderLayout());
        this.appContext = appContext;
        this.service = appContext.planetPlanService;
        this.setup = service.setup();
        SettingsDao settings = appContext.settingsDao;
        market = new PlanetMarket(appContext.marketPriceService, appContext.planetPlanService,
                appContext.sellingFeesService, this::show, status::setText);
        placeField = new PlanetPlaceField(service.places(), this::choose, this::browse);
        facts = new PlanetFacts(appContext.itemIconService, onPlan, onPriceHistory);
        diagram = new PlanetDiagram(appContext.itemIconService, new PlanetDiagram.Listener() {
            @Override
            public void shown(Node node, boolean kept) {
                describe(node, kept);
            }

            @Override
            public void wanted(int typeId) {
                onPlan.accept(typeId);
            }
        });
        scroll = new JScrollPane(diagram);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        dimBox.setSelected(!"false".equals(settings.getOrDefault(SettingsDao.PLANET_DIM, "")));
        dimBox.setToolTipText("Dim the planets, the raw resources and the products that the place you chose doesn't "
                + "have or can't make from what it has");
        dimBox.addActionListener(e -> {
            settings.set(SettingsDao.PLANET_DIM, String.valueOf(dimBox.isSelected()));
            draw();
        });
        Inputs.search(findField, "Find a planet or a product");
        findField.setToolTipText("Shows what it is made from and what it goes into");
        ComboSizing.fix(findField, FIND_WIDTH);
        SuggestionPopup.install(findField, InlineCompletion.Use.SEARCH,
                text -> Completions.matching(text, names(), SUGGESTIONS), name -> name, name -> "");
        findField.addActionListener(e -> find());
        buildUi();
        hint.say("Reading the planets and what is made on them...");
        add(hint, BorderLayout.CENTER);
    }

    private void buildUi() {
        JPanel controls = new JPanel(new WrapFlowLayout(0, 4));
        placeField.parts().forEach(controls::add);
        controls.add(WrapFlowLayout.group(findField));
        controls.add(WrapFlowLayout.group(dimBox));
        status.setForeground(UiColors.muted());
        StarMapColors colors = StarMapColors.ofTheme();
        JPanel below = new JPanel(Layouts.border(16, 0));
        below.setBorder(Borders.empty(0, 6, 6, 0));
        below.add(status, BorderLayout.CENTER);
        below.add(Rows.of(16, legend(colors.hue(PlanetDiagram.BLUE), "Made from"),
                legend(colors.hue(PlanetDiagram.ORANGE), "Goes into"),
                legend(colors.hue(PlanetDiagram.RED), "Not there")), BorderLayout.EAST);
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBorder(Borders.empty(4, 6, 4, 12));
        bar.add(controls, BorderLayout.NORTH);
        bar.add(below, BorderLayout.CENTER);
        bar.add(facts, BorderLayout.SOUTH);
        add(bar, BorderLayout.NORTH);
    }

    private static JComponent legend(Color color, String text) {
        JLabel label = UiColors.mutedLabel(text);
        label.setIcon(new StarMapJumpSteps.Mark(color, UiColors.blend(color, label.getForeground(), 0.5)));
        return label;
    }

    @Override
    void onFirstShown() {
        onShown();
    }

    @Override
    void onShown() {
        setup = service.setup();
        market.load(PriceTerms.savedPlace(appContext.settingsDao, PlanetPlannerPanel.PRICE_KEYS), false);
    }

    private PriceTerms.Terms terms() {
        return PriceTerms.savedTerms(appContext.settingsDao, PlanetPlannerPanel.PRICE_KEYS);
    }

    private void show(PlanetMarket.Loaded newlyLoaded) {
        loaded = newlyLoaded;
        setup = service.placed(setup, loaded.situation());
        draw();
    }

    private void choose(StarMap.Place place, int jumps) {
        setup = setup.in(place, jumps);
        service.save(setup);
        draw();
    }

    private void draw() {
        placeField.show(service.place(setup).orElse(null), setup.jumpsAround());
        PlanetMarket.Loaded from = loaded;
        PlanetPlanSetup wanted = setup;
        PlanetScheme known = drawn != null && drawn.from().chains() == from.chains() ? drawn.scheme() : null;
        BackgroundLoader.load(generation, () -> new Drawn(from,
                known != null ? known : new PlanetScheme(from.chains()), around(wanted)), this::show, "the planets");
    }

    private PlanetNodeText.Around around(PlanetPlanSetup wanted) {
        return service.place(wanted).map(place -> new PlanetNodeText.Around(place.name(),
                service.planetsThere(wanted).orElseThrow())).orElse(null);
    }

    private void show(Drawn newlyDrawn) {
        drawn = newlyDrawn;
        remove(((BorderLayout) getLayout()).getLayoutComponent(BorderLayout.CENTER));
        if (drawn.from().isEmpty()) {
            hint.say(NO_DATA);
            add(hint, BorderLayout.CENTER);
        } else {
            add(scroll, BorderLayout.CENTER);
            diagram.show(drawn.scheme(), drawn.from().chains(),
                    dimBox.isSelected() && drawn.around() != null ? drawn.around().there() : null);
        }
        revalidate();
        repaint();
    }

    private void describe(Node node, boolean kept) {
        facts.show(node, PlanetNodeText.of(node, drawn.scheme(), drawn.from().chains(), drawn.around()),
                drawn.from().prices(), terms().price(), kept);
    }

    private List<String> names() {
        return drawn == null ? List.of() : Completions.shortestFirst(drawn.scheme().columns().stream()
                .flatMap(List::stream).map(diagram::name));
    }

    private void find() {
        String name = findField.getText().strip();
        if (name.isEmpty()) {
            diagram.keep(null);
        } else if (drawn != null) {
            drawn.scheme().columns().stream().flatMap(List::stream)
                    .filter(node -> diagram.name(node).equalsIgnoreCase(name)).findFirst()
                    .ifPresentOrElse(diagram::keep,
                            () -> Inputs.reject(findField, "No planet or planetary product is called that."));
        }
    }

    private void browse() {
        if (!loaded.isEmpty()) {
            new ConstellationsDialog(SwingUtilities.getWindowAncestor(this), appContext.tableServices,
                    appContext.settingsDao, appContext.planetPlanService, loaded.situation(), setup,
                    loaded.selling(terms()), place -> choose(place, 0)).setVisible(true);
        }
    }
}
