package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.service.PlanetAnalysis;
import com.evefarm.service.PlanetAnalysis.Chosen;
import com.evefarm.service.PlanetAnalysis.Selling;
import com.evefarm.service.PlanetPlanService;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;

final class PlanetPlannerPanel extends TabPanel implements Planning {

    static final PriceTerms.Keys PRICE_KEYS =
            new PriceTerms.Keys(SettingsDao.PLANET_MARKET, SettingsDao.PLANET_PRICE, SettingsDao.PLANET_AFTER_FEES);
    private static final String NO_PLACE = "Choose above where your colonies are going to be: a constellation, a "
            + "system or a wormhole.\nBrowse... compares all the constellations.";
    private static final String NO_DATA = "The planets and what is made on them couldn't be read from EVE's data - "
            + "see the log.";
    private static final String NO_PRODUCT = "Choose above what you want to make,\nor double-click it in the list of "
            + "what you can make.";
    private static final int PLAN_TAB = 1;

    private final AppContext appContext;
    private final PlanetPlanService service;
    private final PriceTerms priceTerms;
    private final PlanetMarket market;
    private final PlanetPlaceField placeField;
    private final PlanetProductField productField;
    private final PlanetWorkFields workFields;
    private final JLabel status = new ClippedLabel();
    private final JTabbedPane tabs = new JTabbedPane();
    private final PlanetProductsTab productsTab;
    private final PlanetPlanTab planTab;
    private final PlanetPlaceTab placeTab;
    private final AtomicInteger optionsGeneration = new AtomicInteger();
    private final AtomicInteger planGeneration = new AtomicInteger();
    private PlanetMarket.Loaded loaded = PlanetMarket.Loaded.NOTHING;
    private PlanetPlanSetup setup;

    private record Shown(PlanetAnalysis analysis, Optional<Chosen> chosen) {
    }

    PlanetPlannerPanel(AppContext appContext) {
        super(new BorderLayout());
        this.appContext = appContext;
        this.service = appContext.planetPlanService;
        this.setup = service.setup();
        SettingsDao settings = appContext.settingsDao;
        priceTerms = new PriceTerms(settings, PRICE_KEYS, this::load, this::analyse);
        market = new PlanetMarket(appContext.marketPriceService, appContext.planetPlanService,
                appContext.sellingFeesService, this::show, status::setText);
        placeField = new PlanetPlaceField(service.places(), (place, jumps) -> change(now -> now.in(place, jumps)),
                this::browse);
        productField = new PlanetProductField(appContext.itemIconService,
                (typeId, perDay) -> change(now -> now.making(typeId, perDay)));
        workFields = new PlanetWorkFields(appContext.tableServices, appContext.planetPlanService, this);
        productsTab = new PlanetProductsTab(appContext.tableServices, appContext.settingsDao, this::plan);
        planTab = new PlanetPlanTab(appContext.tableServices, appContext.settingsDao, this);
        placeTab = new PlanetPlaceTab(appContext.tableServices, appContext.settingsDao, this);
        tabs.addTab("What you can make", null, productsTab, "Everything your characters can make there, and what it "
                + "brings");
        tabs.addTab("The plan", null, planTab, "Which character builds what on which planet, for the product you "
                + "chose");
        tabs.addTab("The place", null, placeTab, "The systems, the planets and the raw resources there");
        tabs.setSelectedIndex(Math.clamp(settings.getInt(SettingsDao.PLANET_TAB, 0), 0, tabs.getTabCount() - 1));
        tabs.addChangeListener(e -> settings.set(SettingsDao.PLANET_TAB, String.valueOf(tabs.getSelectedIndex())));
        buildUi();
        sayEverywhere("Reading the planets and what is made on them...");
    }

    private void buildUi() {
        JPanel first = new JPanel(new WrapFlowLayout(0, 4));
        placeField.parts().forEach(first::add);
        productField.parts().forEach(first::add);
        JPanel second = new JPanel(new WrapFlowLayout(0, 4));
        workFields.parts().forEach(second::add);
        second.add(OreTermsBar.part("Market", priceTerms.market()));
        second.add(OreTermsBar.part("Price", priceTerms.price()));
        second.add(WrapFlowLayout.group(priceTerms.fees()));
        second.add(WrapFlowLayout.group(priceTerms.refresh()));
        status.setForeground(UiColors.muted());
        status.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 0));
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 12));
        bar.add(first, BorderLayout.NORTH);
        bar.add(second, BorderLayout.CENTER);
        bar.add(status, BorderLayout.SOUTH);
        add(bar, BorderLayout.NORTH);
        TabBox.ofPage(tabs);
        add(tabs, BorderLayout.CENTER);
    }

    @Override
    void onFirstShown() {
        onShown();
    }

    @Override
    void onShown() {
        setup = service.setup();
        priceTerms.reload();
        load(false);
    }

    @Override
    void refreshCharacterFilter() {
        if (!loaded.isEmpty()) {
            load(false);
        }
    }

    void plan(int typeId) {
        tabs.setSelectedIndex(PLAN_TAB);
        change(now -> now.making(typeId, now.productId() != null && now.productId() == typeId ? now.perDay() : null));
    }

    @Override
    public PlanetPlanSetup setup() {
        return setup;
    }

    @Override
    public void change(UnaryOperator<PlanetPlanSetup> how) {
        PlanetPlanSetup before = setup;
        setup = how.apply(before);
        if (setup.equals(before)) {
            return;
        }
        service.save(setup);
        fill();
        if (!setup.making(null, null).equals(before.making(null, null))) {
            findOptions();
        }
        findPlan();
    }

    private void load(boolean again) {
        market.load(priceTerms.place(), again);
    }

    private void show(PlanetMarket.Loaded newlyLoaded) {
        loaded = newlyLoaded;
        setup = service.placed(setup, loaded.situation());
        fill();
        analyse();
    }

    private void fill() {
        placeField.show(service.place(setup).orElse(null), setup.jumpsAround());
        productField.show(loaded.chains(), setup.productId(), setup.perDay());
        workFields.show(loaded.situation(), setup);
    }

    private void analyse() {
        findOptions();
        findPlan();
    }

    private Optional<PlanetAnalysis> analysis(PlanetMarket.Loaded from, PlanetPlanSetup wanted, Selling selling) {
        return service.analysis(from.situation(), wanted, selling);
    }

    private void findOptions() {
        PlanetMarket.Loaded from = loaded;
        PlanetPlanSetup wanted = setup;
        Selling selling = from.selling(priceTerms.terms());
        BackgroundLoader.load(optionsGeneration,
                () -> analysis(from, wanted, selling).map(PlanetAnalysis::options), options -> {
                    if (options.isPresent() && !from.isEmpty()) {
                        productsTab.show(options.get(), from.chains());
                    } else {
                        productsTab.say(whyNothing(from));
                    }
                }, "what can be made on the planets");
    }

    private void findPlan() {
        PlanetMarket.Loaded from = loaded;
        PlanetPlanSetup wanted = setup;
        Selling selling = from.selling(priceTerms.terms());
        BackgroundLoader.load(planGeneration, () -> analysis(from, wanted, selling)
                .map(analysis -> new Shown(analysis, analysis.chosen())), shown -> {
            if (shown.isEmpty() || from.isEmpty()) {
                planTab.say(whyNothing(from));
                placeTab.say(whyNothing(from));
                return;
            }
            placeTab.show(shown.get().analysis().area().systems(), from.situation(), wanted);
            shown.get().chosen().ifPresentOrElse(chosen -> planTab.show(chosen, from.chains(), wanted,
                            typeId -> selling.prices().price(typeId, selling.price())),
                    () -> planTab.say(NO_PRODUCT));
        }, "the plan for the planets");
    }

    private static String whyNothing(PlanetMarket.Loaded from) {
        return from.isEmpty() ? NO_DATA : NO_PLACE;
    }

    private void sayEverywhere(String text) {
        productsTab.say(text);
        planTab.say(text);
        placeTab.say(text);
    }

    private void browse() {
        if (!loaded.isEmpty()) {
            new ConstellationsDialog(SwingUtilities.getWindowAncestor(this), appContext.tableServices,
                    appContext.settingsDao, appContext.planetPlanService, loaded.situation(), setup,
                    loaded.selling(priceTerms.terms()), place -> change(now -> now.in(place, 0))).setVisible(true);
        }
    }
}
