package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;

import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.util.function.IntConsumer;

final class RefiningPanel extends TabPanel {

    private final AppContext appContext;
    private final OreTermsBar bar;
    private final OreMarket market;
    private final RefiningPileTab pile;
    private final RefiningNeedsTab needs;
    private final RefiningYieldsTab yields;
    private OreMarket.Loaded loaded = OreMarket.Loaded.NOTHING;

    RefiningPanel(AppContext appContext, IntConsumer openHistory) {
        super(new BorderLayout());
        this.appContext = appContext;
        SettingsDao settings = appContext.settingsDao;
        bar = new OreTermsBar(appContext.settingsDao, appContext.characterService, appContext.refiningService,
                this::load, this::showLoaded, this::refiningChanged);
        bar.addFeesHere();
        market = OreMarket.ofOres(appContext, this::show, bar::say);
        pile = new RefiningPileTab(appContext.tableServices, appContext.settingsDao, appContext.assetService,
                appContext.corporationService, openHistory);
        needs = new RefiningNeedsTab(appContext.tableServices, appContext.settingsDao, openHistory);
        yields = new RefiningYieldsTab(appContext.tableServices, appContext.refiningService);
        JTabbedPane tabs = new JTabbedPane();
        TabBox.ofPage(tabs);
        tabs.addTab("What you have", null, pile, "What your ore, ice and gas bring refined, raw or compressed");
        tabs.addTab("What you need", null, needs, "The cheapest ore to buy for the minerals you need");
        tabs.addTab("Yields", null, yields, "How well each of your characters refines");
        tabs.setSelectedIndex(Math.clamp(settings.getInt(SettingsDao.REFINING_TAB, 0), 0, tabs.getTabCount() - 1));
        tabs.addChangeListener(e -> settings.set(SettingsDao.REFINING_TAB, String.valueOf(tabs.getSelectedIndex())));
        add(bar, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
    }

    @Override
    void onFirstShown() {
        onShown();
    }

    @Override
    void onShown() {
        bar.reload();
        yields.reload();
        load(false);
    }

    @Override
    void refreshCharacterFilter() {
        yields.reload();
        if (!loaded.isEmpty()) {
            load(false);
        }
    }

    private void load(boolean again) {
        market.load(bar.place(), again);
    }

    private void refiningChanged() {
        yields.reload();
        if (!loaded.isEmpty()) {
            show(loaded.with(appContext.refiningService.refining()));
        }
    }

    private void show(OreMarket.Loaded newlyLoaded) {
        loaded = newlyLoaded;
        bar.show(newlyLoaded.refining());
        showLoaded();
    }

    private void showLoaded() {
        pile.show(loaded, bar.terms());
        needs.show(loaded);
    }
}
