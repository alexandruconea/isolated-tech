package com.evefarm.ui;

import com.evefarm.AppContext;
import com.evefarm.model.IndustryJobRow;
import com.evefarm.service.BuildRankingService;
import com.evefarm.service.CorporationService;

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
    private final MarketOrdersPanel marketOrdersPanel;
    private final StandingsPanel standingsPanel;
    private final AgentsPanel agentsPanel;
    private final StarMapPanel starMapPanel;
    private final IndustryPanel industryPanel;
    private final PlanetPlannerPanel planetPlannerPanel;
    private final PriceHistoryPanel priceHistoryPanel;

    MainPages(Frame owner, AppContext appContext, BiConsumer<String, String> notifier) {
        this.owner = owner;
        this.appContext = appContext;
        marketOrdersPanel = new MarketOrdersPanel(appContext);
        standingsPanel = new StandingsPanel(appContext, this::showOnMap);
        agentsPanel = new AgentsPanel(appContext, this::showOnMap);
        starMapPanel = new StarMapPanel(appContext, this::showInAgents);
        industryPanel = new IndustryPanel(appContext);
        planetPlannerPanel = new PlanetPlannerPanel(appContext);
        priceHistoryPanel = new PriceHistoryPanel(appContext);

        addValues();
        addWallet();
        tab("lpStore", "LP Store", FontAwesome.bar("star", "lp-store"),
                new LpStoreTabs(appContext, this::showStandings));
        tab("kills", "NPC Kills", "crosshairs", new NpcKillsPanel(appContext));
        tab("abyss", "Abyss", "hurricane", new AbyssPanel(appContext, notifier));
        tab(MAP_PAGE, "Map", "map", starMapPanel);
        addIndustry();
        addPlanets();
        addMining();
        group(STANDINGS_GROUP, "Standings", "scale-balanced",
                page(STANDINGS_PAGE, "Standings", "ranking-star", standingsPanel),
                page(AGENTS_PAGE, "Agents", "id-badge", agentsPanel));
        group("skills", "Skills", "brain",
                page("skills", "Planner", "brain", new SkillsPanel(appContext)),
                page("clones", "Clones", "dna", new ClonesPanel(appContext)));

        appContext.marketWatchService.addListener(() -> SwingUtilities.invokeLater(() -> {
            if (marketOrdersPanel.isShowing()) {
                marketOrdersPanel.onShown();
            }
        }));
    }

    MainTabs tabs() {
        return tabs;
    }

    void open() {
        rebuildTabs();
        SwingUtilities.invokeLater(starMapPanel::startOverlay);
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

    private void addValues() {
        group("group.values", "Values", "chart-column",
                page("values", "Values", "chart-pie", new ValuesPanel(appContext)),
                page("tracker", "Tracker", "chart-line", new TrackerPanel(appContext)),
                page("forecast", "Forecast", "arrow-trend-up", new ForecastPage(appContext)),
                page("assets", "Assets", FontAwesome.menu("box", "assets"), new AssetsPanel(appContext)));
    }

    private void addWallet() {
        group("group.wallet", "Wallet", "wallet",
                page("journal", "Journal", "book", new DataTablePanel<>(appContext, "journal",
                        new JournalTableModel(), "entries",
                        "Nothing in the journal yet.\nRun Update > Journal to read it from EVE.", () -> Stream.concat(
                                appContext.journalService.getJournalRows().stream(),
                                appContext.corporationService.journalRows().stream()).toList())),
                page("transactions", "Transactions", "right-left", new DataTablePanel<>(appContext,
                        "transactions", new TransactionsTableModel(), "transactions",
                        "No transactions yet.\nRun Update > Transactions to read them from EVE.", () -> Stream.concat(
                                appContext.transactionService.getTransactionRows().stream(),
                                appContext.corporationService.transactionRows().stream()).toList())),
                page("marketOrders", "Market Orders", "tag", marketOrdersPanel),
                page("contracts", "Contracts", "handshake", new ContractsPanel(appContext)));
    }

    private void addIndustry() {
        group(INDUSTRY_GROUP, "Industry", "industry",
                page(CALCULATOR_PAGE, "Calculator", "calculator", industryPanel),
                page("whatToBuild", "What to Build", FontAwesome.menu("arrow-trend-up", "what-to-build"),
                        new WhatToBuildPanel(appContext, industryPanel::rankingSettings, this::showInCalculator)),
                page("industryJobs", "Jobs", "hammer", new DataTablePanel<>(appContext, "industryJobs",
                        new IndustryJobsTableModel(), "jobs",
                        "No industry jobs yet.\nRun Update > Industry Jobs to read them from EVE.",
                        () -> CorporationService.merged(
                                appContext.industryJobService.getJobRows(null),
                                appContext.corporationService.jobRows(), IndustryJobRow::jobId))),
                page("blueprints", "Blueprints", FontAwesome.menu("file-lines", "blueprints"), new DataTablePanel<>(
                        appContext, "blueprints", new BlueprintsTableModel(), "blueprints",
                        "No blueprints yet.\nRun Update > Blueprints to read them from EVE.", () -> Stream.concat(
                                appContext.blueprintService.getBlueprintRows().stream(),
                                appContext.corporationService.blueprintRows().stream()).toList())));
    }

    private void addPlanets() {
        group(PLANETS_GROUP, "Planets", "earth-europe",
                page("planetary", "Colonies", "earth-europe", new PlanetaryPanel(appContext)),
                page(PLANET_PLANNER_PAGE, "Planner", "calculator", planetPlannerPanel),
                page("planetSchema", "Schematics", "sitemap",
                        new PlanetSchemaPanel(appContext, this::planOnPlanets, this::showPriceHistory)));
    }

    private void addMining() {
        group(MINING_GROUP, "Mining", "gem",
                page("oreValues", "What to Mine", "gem", new OreValuesPanel(appContext, this::showPriceHistory)),
                page("refining", "Refining", "recycle", new RefiningPanel(appContext, this::showPriceHistory)),
                page(PRICE_HISTORY_PAGE, "Price History", "chart-line", priceHistoryPanel),
                page("compareMarkets", "Compare Markets", "right-left",
                        new CompareMarketsPanel(appContext, this::showPriceHistory)),
                page("mining", "Ledger", "book", new MiningPanel(appContext)));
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
            starMapPanel.closeOverlay();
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
        standingsPanel.reveal(target);
    }

    private void showInCalculator(BuildRankingService.Ranked ranked) {
        open(INDUSTRY_GROUP, CALCULATOR_PAGE);
        industryPanel.open(ranked.choice().blueprintId(), ranked.source() == BuildRankingService.Source.INVENTED,
                ranked.me(), ranked.te());
    }

    private void planOnPlanets(int typeId) {
        open(PLANETS_GROUP, PLANET_PLANNER_PAGE);
        planetPlannerPanel.plan(typeId);
    }

    private void showPriceHistory(int typeId) {
        open(MINING_GROUP, PRICE_HISTORY_PAGE);
        priceHistoryPanel.open(typeId);
    }

    private void showInAgents(long agentId) {
        open(STANDINGS_GROUP, AGENTS_PAGE);
        agentsPanel.reveal(agentId);
    }

    private void showOnMap(long agentId) {
        open(MAP_PAGE, MAP_PAGE);
        starMapPanel.showAgent(agentId);
    }

    private void open(String groupKey, String pageKey) {
        Set<String> hidden = TabVisibility.readHidden(appContext.settingsDao);
        if (hidden.remove(pageKey)) {
            TabVisibility.writeHidden(appContext.settingsDao, hidden);
            rebuildTabs();
        }
        TabPanel panel = groups.get(groupKey).panel();
        tabs.select(panel);
        if (panel instanceof SubTabs subTabs) {
            subTabs.pages().stream()
                    .filter(page -> page.key().equals(pageKey))
                    .findFirst()
                    .ifPresent(subTabs::select);
        }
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

    private static SubTabs.Page page(String key, String title, String icon, TabPanel panel) {
        return page(key, title, FontAwesome.menu(icon), panel);
    }

    private static SubTabs.Page page(String key, String title, Icon icon, TabPanel panel) {
        return new SubTabs.Page(key, title, icon, panel);
    }
}
