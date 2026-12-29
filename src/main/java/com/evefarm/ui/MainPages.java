package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.model.IndustryJobRow;
import com.evefarm.service.BuildRankingService;
import com.evefarm.service.CorporationService;
import com.evefarm.service.MarketPlaces;
import com.evefarm.service.OreFacts;
import com.evefarm.service.StructureRigs;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.util.Threads;

import javax.swing.Icon;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import java.awt.Frame;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

final class MainPages {

    private record Group(String key, String label, Icon icon, TabPanel panel, List<SubTabs.Page> pages) {

        boolean hasSubTabs() {
            return pages.size() > 1;
        }

        List<String> pageKeys() {
            return pages.stream().map(SubTabs.Page::key).toList();
        }
    }

    private static final String STANDINGS_GROUP = "group.standings";
    private static final String STANDINGS_PAGE = "standings";
    private static final String AGENTS_PAGE = "agents";
    private static final String INDUSTRY_GROUP = "group.industry";
    private static final String CALCULATOR_PAGE = "industry";
    private static final String PLANETS_GROUP = "group.planets";
    private static final String PLANET_PLANNER_PAGE = "planetPlanner";
    private static final String MINING_GROUP = "group.mining";
    private static final String PRICE_HISTORY_PAGE = "priceHistory";
    private static final String MAP_PAGE = "map";

    private final Frame owner;
    private final AppContext appContext;
    private final Map<String, Group> groups = new LinkedHashMap<>();
    private final MainTabs tabs = new MainTabs(TabPanel::onShown, this::showTabMenu);
    private final LazyPage<MarketOrdersPanel> marketOrders;
    private final LazyPage<StandingsPanel> standings;
    private final LazyPage<AgentsPanel> agents;
    private final LazyPage<StarMapPanel> map;
    private final LazyPage<IndustryPanel> calculator;
    private final LazyPage<PlanetPlannerPanel> planetPlanner;
    private final LazyPage<PriceHistoryPanel> priceHistory;

    MainPages(Frame owner, AppContext appContext, BiConsumer<String, String> notifier) {
        this.owner = owner;
        this.appContext = appContext;
        marketOrders = new LazyPage<>(() -> new MarketOrdersPanel(appContext.tableServices, appContext.settingsDao,
                appContext.marketOrderService, appContext.corporationService));
        standings = new LazyPage<>(() -> new StandingsPanel(appContext.tableServices, appContext.settingsDao,
                appContext.agentImportService, appContext.standingService, this::showOnMap));
        agents = new LazyPage<>(() -> new AgentsPanel(appContext.tableServices, appContext.agentService,
                appContext.agentImportService, appContext.settingsDao, this::showOnMap));
        map = new LazyPage<>(() -> new StarMapPanel(appContext, this::showInAgents));
        calculator = new LazyPage<>(() -> new IndustryPanel(appContext));
        planetPlanner = new LazyPage<>(() -> new PlanetPlannerPanel(appContext));
        priceHistory = new LazyPage<>(() -> new PriceHistoryPanel(appContext));

        addValues();
        addWallet();
        tab("market", "Market", "cart-shopping", new LazyPage<>(() -> new MarketPanel(appContext)));
        tab("lpStore", "LP Store", FontAwesome.bar("star", "lp-store"),
                new LpStoreTabs(appContext, this::showStandings));
        tab("kills", "NPC Kills", "crosshairs", new NpcKillsPanel(appContext));
        tab("abyss", "Abyss", "hurricane", new LazyPage<>(() -> new AbyssPanel(appContext, notifier)));
        tab(MAP_PAGE, "Map", "map", map);
        addIndustry();
        addPlanets();
        addMining();
        group(STANDINGS_GROUP, "Standings", "scale-balanced",
                page(STANDINGS_PAGE, "Standings", "ranking-star", standings),
                page(AGENTS_PAGE, "Agents", "id-badge", agents));
        group("skills", "Skills", "brain",
                page("skills", "Planner", "brain", () -> new SkillsPanel(appContext)),
                page("clones", "Clones", "dna", () -> new ClonesPanel(appContext.cloneService,
                        appContext.characterService, appContext.itemIconService)));

        appContext.marketWatchService.addListener(() -> SwingUtilities.invokeLater(
                () -> marketOrders.ifShowing(MarketOrdersPanel::onShown)));
    }

    MainTabs tabs() {
        return tabs;
    }

    void open() {
        Threads.start("bundled-lists", MainPages::readBundledLists);
        if (new StarMapOverlaySettings(appContext.settingsDao).isOn()) {
            map.page();
        }
        rebuildTabs();
        SwingUtilities.invokeLater(() -> map.ifMade(StarMapPanel::startOverlay));
    }

    void onCharactersChanged() {
        groups.values().forEach(group -> group.panel().refreshCharacterFilter());
    }

    void onDataUpdated() {
        TabPanel selected = tabs.selected();
        groups.values().forEach(group -> group.panel().onDataUpdated(group.panel() == selected));
    }

    void chooseShown() {
        List<TabVisibilityDialog.Group> choices = orderedGroups().stream()
                .map(group -> new TabVisibilityDialog.Group(group.key(), group.label(), group.pages().stream()
                        .map(page -> new TabVisibilityDialog.Page(page.key(), page.title())).toList()))
                .toList();
        TabVisibilityDialog dialog = new TabVisibilityDialog(owner, appContext.settingsDao, choices,
                this::rebuildTabs);
        dialog.setVisible(true);
    }

    private static void readBundledLists() {
        MarketPlaces.all();
        StructureRigs.byId(0);
        OreFacts.oldName(0);
    }

    private void addValues() {
        group("group.values", "Values", "chart-column",
                page("values", "Values", "chart-pie", () -> new ValuesPanel(appContext)),
                page("tracker", "Tracker", "chart-line", () -> new TrackerPanel(appContext)),
                page("forecast", "Forecast", "arrow-trend-up", () -> new ForecastPage(appContext.characterService,
                        appContext.corporationTracker, appContext.trackerCombinationService,
                        appContext.forecastSettings)),
                page("assets", "Assets", FontAwesome.menu("box", "assets"),
                        () -> new AssetsPanel(appContext.tableServices, appContext.assetService,
                                appContext.corporationService)));
    }

    private void addWallet() {
        group("group.wallet", "Wallet", "wallet",
                page("journal", "Journal", "book", () -> new DataTablePanel<>(appContext.tableServices, "journal",
                        new JournalTableModel(), "entry",
                        "Nothing in the journal yet.\nRun Update > Journal to read it from EVE.", () -> Stream.concat(
                                appContext.journalService.getJournalRows().stream(),
                                appContext.corporationService.journalRows().stream()).toList())),
                page("transactions", "Transactions", "right-left", () -> new DataTablePanel<>(appContext.tableServices,
                        "transactions", new TransactionsTableModel(), "transaction",
                        "No transactions yet.\nRun Update > Transactions to read them from EVE.", () -> Stream.concat(
                                appContext.transactionService.getTransactionRows().stream(),
                                appContext.corporationService.transactionRows().stream()).toList())),
                page("marketOrders", "Market Orders", "tag", marketOrders),
                page("contracts", "Contracts", "handshake",
                        () -> new ContractsPanel(appContext.tableServices, appContext.contractService,
                                appContext.corporationService)));
    }

    private void addIndustry() {
        group(INDUSTRY_GROUP, "Industry", "industry",
                page(CALCULATOR_PAGE, "Calculator", "calculator", calculator),
                page("whatToBuild", "What to Build", FontAwesome.menu("arrow-trend-up", "what-to-build"),
                        () -> new WhatToBuildPanel(appContext.tableServices, appContext.settingsDao,
                                appContext.buildRankingService, appContext.characterService,
                                () -> calculator.page().rankingSettings(), this::showInCalculator)),
                page("industryJobs", "Jobs", "hammer",
                        () -> new DataTablePanel<>(appContext.tableServices, "industryJobs",
                                new IndustryJobsTableModel(), "job",
                                "No industry jobs yet.\nRun Update > Industry Jobs to read them from EVE.",
                                () -> CorporationService.merged(appContext.industryJobService.getJobRows(null),
                                        appContext.corporationService.jobRows(), IndustryJobRow::jobId))),
                page("blueprints", "Blueprints", FontAwesome.menu("file-lines", "blueprints"),
                        () -> new DataTablePanel<>(appContext.tableServices, "blueprints",
                                new BlueprintsTableModel(), "blueprint",
                                "No blueprints yet.\nRun Update > Blueprints to read them from EVE.",
                                () -> Stream.concat(appContext.blueprintService.getBlueprintRows().stream(),
                                        appContext.corporationService.blueprintRows().stream()).toList())));
    }

    private void addPlanets() {
        group(PLANETS_GROUP, "Planets", "earth-europe",
                page("planetary", "Colonies", "earth-europe",
                        () -> new PlanetaryPanel(appContext.planetaryService, appContext.characterService,
                                appContext.settingsDao, appContext.itemIconService)),
                page(PLANET_PLANNER_PAGE, "Planner", "calculator", planetPlanner),
                page("planetSchema", "Schematics", "sitemap",
                        () -> new PlanetSchemaPanel(appContext, this::planOnPlanets, this::showPriceHistory)),
                page("planetTemplates", "Templates", "layer-group", () -> new PlanetTemplatesPanel(appContext)));
    }

    private void addMining() {
        group(MINING_GROUP, "Mining", "gem",
                page("oreValues", "What to Mine", "gem",
                        () -> new OreValuesPanel(appContext, this::showPriceHistory)),
                page("refining", "Refining", "recycle",
                        () -> new RefiningPanel(appContext, this::showPriceHistory)),
                page(PRICE_HISTORY_PAGE, "Price History", "chart-line", priceHistory),
                page("compareMarkets", "Compare Markets", "right-left",
                        () -> new CompareMarketsPanel(appContext, this::showPriceHistory)),
                page("mining", "Ledger", "book", () -> new MiningPanel(appContext.tableServices,
                        appContext.settingsDao, appContext.miningService)));
    }

    private void rebuildTabs() {
        Set<String> hidden = TabVisibility.readHidden(appContext.settingsDao);
        List<MainTabs.Tab> shown = new ArrayList<>();
        for (Group group : orderedGroups()) {
            boolean visible = group.hasSubTabs() && group.panel() instanceof SubTabs subTabs
                    ? subTabs.showPages(hidden) : !hidden.contains(group.key());
            if (visible) {
                shown.add(new MainTabs.Tab(group.label(), group.icon(), group.panel()));
            }
        }
        tabs.setTabs(shown);
        if (hidden.contains(MAP_PAGE)) {
            map.ifMade(StarMapPanel::closeOverlay);
        }
    }

    private List<Group> orderedGroups() {
        Map<String, List<String>> pageKeys = new LinkedHashMap<>();
        groups.forEach((key, group) -> pageKeys.put(key, group.pageKeys()));
        return TabVisibility.orderGroups(TabVisibility.readOrder(appContext.settingsDao), pageKeys).stream()
                .map(groups::get).toList();
    }

    private void showTabMenu(TabPanel panel, MouseEvent e) {
        groups.values().stream().filter(group -> group.panel() == panel).findFirst()
                .ifPresent(group -> showTabMenu(e, group.pageKeys()));
    }

    private void showTabMenu(MouseEvent e, List<String> pageKeys) {
        Set<String> hidden = TabVisibility.readHidden(appContext.settingsDao);
        boolean othersShown = groups.values().stream().flatMap(group -> group.pageKeys().stream())
                .anyMatch(key -> !hidden.contains(key) && !pageKeys.contains(key));
        JPopupMenu menu = new JPopupMenu();
        JMenuItem close = new JMenuItem("Close Tab", FontAwesome.menu("xmark"));
        close.setEnabled(othersShown);
        close.addActionListener(event -> closeTab(pageKeys));
        JMenuItem showTabs = new JMenuItem("Show Tabs...", FontAwesome.menu("eye"));
        showTabs.addActionListener(event -> chooseShown());
        menu.add(close);
        menu.addSeparator();
        menu.add(showTabs);
        menu.show(e.getComponent(), e.getX(), e.getY());
    }

    private void closeTab(List<String> pageKeys) {
        Set<String> hidden = TabVisibility.readHidden(appContext.settingsDao);
        hidden.addAll(pageKeys);
        TabVisibility.writeHidden(appContext.settingsDao, hidden);
        rebuildTabs();
    }

    private void showStandings(StandingTarget target) {
        open(STANDINGS_GROUP, STANDINGS_PAGE);
        standings.page().reveal(target);
    }

    private void showInCalculator(BuildRankingService.Ranked ranked) {
        open(INDUSTRY_GROUP, CALCULATOR_PAGE);
        calculator.page().open(ranked.choice().blueprintId(),
                ranked.source() == BuildRankingService.Source.INVENTED, ranked.me(), ranked.te());
    }

    private void planOnPlanets(int typeId) {
        open(PLANETS_GROUP, PLANET_PLANNER_PAGE);
        planetPlanner.page().plan(typeId);
    }

    void showPriceHistory(int typeId) {
        open(MINING_GROUP, PRICE_HISTORY_PAGE);
        priceHistory.page().open(typeId);
    }

    private void showInAgents(long agentId) {
        open(STANDINGS_GROUP, AGENTS_PAGE);
        agents.page().reveal(agentId);
    }

    private void showOnMap(long agentId) {
        open(MAP_PAGE, MAP_PAGE);
        map.page().showAgent(agentId);
    }

    private void open(String groupKey, String pageKey) {
        Set<String> hidden = TabVisibility.readHidden(appContext.settingsDao);
        if (hidden.remove(pageKey)) {
            TabVisibility.writeHidden(appContext.settingsDao, hidden);
            rebuildTabs();
        }
        TabPanel panel = groups.get(groupKey).panel();
        if (panel instanceof SubTabs subTabs) {
            subTabs.pages().stream()
                    .filter(page -> page.key().equals(pageKey))
                    .findFirst()
                    .ifPresent(panel == tabs.selected() ? subTabs::select : subTabs::choose);
        }
        tabs.select(panel);
    }

    private void group(String key, String label, String icon, SubTabs.Page... pages) {
        groups.put(key, new Group(key, label, FontAwesome.bar(icon),
                new SubTabs(appContext.settingsDao, key, pages), List.of(pages)));
    }

    private void tab(String key, String label, String icon, TabPanel panel) {
        tab(key, label, FontAwesome.bar(icon), panel);
    }

    private void tab(String key, String label, Icon barIcon, TabPanel panel) {
        groups.put(key, new Group(key, label, barIcon, panel,
                List.of(new SubTabs.Page(key, label, barIcon, panel))));
    }

    private static SubTabs.Page page(String key, String title, String icon, Supplier<TabPanel> maker) {
        return page(key, title, FontAwesome.menu(icon), maker);
    }

    private static SubTabs.Page page(String key, String title, Icon icon, Supplier<TabPanel> maker) {
        return new SubTabs.Page(key, title, icon, new LazyPage<>(maker));
    }

    private static SubTabs.Page page(String key, String title, String icon, LazyPage<?> page) {
        return new SubTabs.Page(key, title, FontAwesome.menu(icon), page);
    }
}
