package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.AgentRow;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.Shortcuts;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarSystem;
import com.evefarm.service.AgentImportService;
import com.evefarm.service.AgentService;
import com.evefarm.service.AutopilotService;
import com.evefarm.service.CharacterLocationService;
import com.evefarm.service.CharacterLocationService.Located;
import com.evefarm.service.CharacterService;
import com.evefarm.service.IntelService;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.JumpPlanner;
import com.evefarm.service.JumpPlanner.Way;
import com.evefarm.service.JumpService;
import com.evefarm.service.StarMapLiveService;
import com.evefarm.service.StarMapLiveService.Live;
import com.evefarm.service.StarMapService;
import com.evefarm.service.StarMapService.MyData;
import com.evefarm.service.WormholeService;
import com.evefarm.ui.StarMapFacts.Fact;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.InlineCompletion;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.util.DateUtil;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Insets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongConsumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class StarMapPanel extends TabPanel {

    private static final int REFRESH_MILLIS = 60_000;
    private static final int INTEL_MILLIS = 5_000;
    private static final int SIDE_WIDTH = 296;
    private static final int TAB_SIDES = 7;
    private static final long JITA = 30_000_142L;

    private final AgentService agentService;
    private final AgentImportService agentImportService;
    private final SettingsDao settingsDao;

    private final JTextField searchField = new JTextField(20);
    private final JComboBox<StarMapLayer> layerCombo = new JComboBox<>(StarMapLayer.values());
    private final JCheckBox charactersCheck = new JCheckBox("My characters");
    private final JCheckBox wormholesCheck = new JCheckBox("Thera and Turnur");
    private final JButton rangeButton = new JButton(FontAwesome.icon("xmark", FontAwesome::neutral, 12));
    private final JLabel statusLabel = UiColors.mutedLabel(" ");
    private final StarMapView view = new StarMapView(this::factsUnderPointer, this::cardOf, new ViewActions());
    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel layerLabel = new JLabel(" ");
    private final StarMapList ranking = new StarMapList(this::choose);
    private final StarMapColors colors = StarMapColors.ofTheme();

    private final StarMapData data;
    private final StarMapMoves moves;
    private final StarMapPilots pilots;
    private final StarMapIntel intel = new StarMapIntel();
    private final StarMapAutopilot autopilot;
    private final StarMapRoutes routes;
    private final StarMapFollower follower;
    private final StarMapOverlay overlay;
    private final StarMapJumpPane jumpPane;
    private final StarMapJumps jumps;
    private final StarMapPins pins;
    private final StarMapSystemActions systemActions;
    private final StarMapStations stations;
    private final StarMapSystemPane systemPane;

    private final AtomicInteger agentGeneration = new AtomicInteger();
    private int selected = -1;
    private Long wantedAgent;
    private boolean followingBegins;
    private boolean jumping;

    public StarMapPanel(AppContext appContext, LongConsumer showInAgents) {
        this(appContext.starMapService, appContext.starMapLiveService, appContext.wormholeService,
                appContext.characterLocationService, appContext.agentService,
                appContext.agentImportService, appContext.jumpService, appContext.autopilotService,
                appContext.characterService, appContext.itemIconService, appContext.settingsDao, showInAgents);
        readIntel(appContext.intelService);
    }

    StarMapPanel(StarMapService mapService, StarMapLiveService liveService, WormholeService wormholeService,
                 CharacterLocationService locationService, AgentService agentService,
                 AgentImportService agentImportService, JumpService jumpService, AutopilotService autopilotService,
                 CharacterService characterService, ItemIconService icons, SettingsDao settingsDao,
                 LongConsumer showInAgents) {
        super(new BorderLayout());
        this.agentService = agentService;
        this.agentImportService = agentImportService;
        this.settingsDao = settingsDao;
        data = new StarMapData(mapService, liveService, wormholeService, view::showMessage, new DataListener());
        moves = new StarMapMoves(data, view, tabs, () -> selected, this::reselect);
        pilots = new StarMapPilots(locationService, icons);
        autopilot = new StarMapAutopilot(autopilotService, characterService, icons, view, this::sent);
        routes = new StarMapRoutes(data, moves, autopilot, settingsDao, colors, new RoutesPage());
        follower = new StarMapFollower(locationService, characterService, settingsDao, this::isWatched, this::followed,
                this::followAnew);
        overlay = StarMapOverlay.of(settingsDao, icons, surroundings());
        jumpPane = new StarMapJumpPane(jumpService, icons, settingsDao, this::facts, pilots::namesIn,
                new JumpActions());
        jumps = jumpPane.jumps();
        pins = new StarMapPins(this, settingsDao, this::showPins);
        systemActions = new StarMapSystemActions(this, data, autopilot, routes, jumps, pins, new SystemPage());
        stations = new StarMapStations(icons, this::agentsAt, showInAgents, autopilot);
        systemPane = new StarMapSystemPane(systemActions, stations);
        buildUi();
        restoreChoices();
        listen();
        layerLabel.setText(layer().rankingTitle());
        layerCombo.setToolTipText(layer().description());
        showRoute();
        new Timer(REFRESH_MILLIS, e -> refreshWhileOpen()).start();
    }

    private void buildUi() {
        Inputs.search(searchField, "Find a system, constellation or region");
        layerCombo.setMaximumRowCount(StarMapLayer.values().length);
        charactersCheck.setToolTipText("Show where your characters are. Isolated Tech asks EVE once a minute, only "
                + "while the map or its overlay is open.");
        wormholesCheck.setToolTipText("Show the wormholes of Thera and Turnur on the map. While the map or "
                + "its overlay is open, they are read from eve-scout.com every 5 minutes.");
        rangeButton.putClientProperty("JButton.buttonType", "roundRect");
        rangeButton.setHorizontalTextPosition(SwingConstants.LEADING);
        rangeButton.setFocusable(false);
        rangeButton.setVisible(false);
        JPanel toolbar = new JPanel(new WrapFlowLayout(8, 6));
        toolbar.add(moves.buttons());
        toolbar.add(searchField);
        toolbar.add(WrapFlowLayout.group(new JLabel("Show:"), layerCombo));
        toolbar.add(charactersCheck);
        toolbar.add(wormholesCheck);
        toolbar.add(follower.chooser());
        toolbar.add(overlay.control());
        toolbar.add(routes.avoidButton());
        toolbar.add(rangeButton);

        Titles.bold(layerLabel);
        layerLabel.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
        JPanel rankingPane = new JPanel(new BorderLayout(0, 8));
        rankingPane.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        rankingPane.add(layerLabel, BorderLayout.NORTH);
        rankingPane.add(ranking.scrolling(), BorderLayout.CENTER);

        tabs.addTab("Ranking", rankingPane);
        tabs.addTab("System", systemPane);
        tabs.addTab("Route", routes.pane());
        tabs.addTab("Jump", jumpPane);
        tabs.setPreferredSize(new Dimension(SIDE_WIDTH, 100));
        Insets tabInsets = UIManager.getInsets("TabbedPane.tabInsets");
        if (tabInsets != null) {
            tabs.putClientProperty("JTabbedPane.tabInsets",
                    new Insets(tabInsets.top, TAB_SIDES, tabInsets.bottom, TAB_SIDES));
        }

        view.setBorder(new RoundedEdge(colors.border()));
        JPanel center = new JPanel(new BorderLayout());
        center.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        center.add(view, BorderLayout.CENTER);
        center.add(new ResizableSide(tabs, SIDE_WIDTH, settingsDao, SettingsDao.STAR_MAP_SIDE_WIDTH),
                BorderLayout.EAST);

        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 10, 6, 10));
        add(toolbar, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
    }

    private void restoreChoices() {
        settingsDao.getEnum(SettingsDao.STAR_MAP_LAYER, StarMapLayer.class).ifPresent(layerCombo::setSelectedItem);
        charactersCheck.setSelected("true".equals(settingsDao.getOrDefault(SettingsDao.STAR_MAP_CHARACTERS, "false")));
        wormholesCheck.setSelected("true".equals(settingsDao.getOrDefault(SettingsDao.STAR_MAP_WORMHOLES, "false")));
    }

    private void listen() {
        SuggestionPopup.install(searchField, InlineCompletion.Use.SEARCH,
                text -> data.map().suggest(text, StarMapData.SUGGESTIONS), StarMap.Place::name, StarMap.Place::detail);
        searchField.addActionListener(e -> search());
        layerCombo.addActionListener(e -> {
            settingsDao.set(SettingsDao.STAR_MAP_LAYER, layer().name());
            showLayer();
            tabs.setSelectedIndex(0);
        });
        charactersCheck.addActionListener(e -> {
            settingsDao.set(SettingsDao.STAR_MAP_CHARACTERS, String.valueOf(charactersCheck.isSelected()));
            loadPilots();
        });
        wormholesCheck.addActionListener(e -> {
            settingsDao.set(SettingsDao.STAR_MAP_WORMHOLES, String.valueOf(wormholesCheck.isSelected()));
            showRoute();
            showSystem();
            loadWormholes(() -> {
            });
        });
        rangeButton.addActionListener(e -> systemPane.turnJumpRangeOff());
        tabs.addChangeListener(e -> tabOpened());
        agentImportService.addImportListener(() -> SwingUtilities.invokeLater(stations::readAgents));
        moves.listen(this);
    }

    void readIntel(IntelService service) {
        tabs.addTab("Intel", intel.read(service, this::choose));
        service.addListener(() -> SwingUtilities.invokeLater(this::showIntel));
        new Timer(INTEL_MILLIS, e -> {
            if (isWatched()) {
                showIntel();
            }
        }).start();
        showIntel();
    }

    private void showIntel() {
        if (intel.show(data.map(), view)) {
            showSystem();
            overlay.refresh();
        }
    }

    private void search() {
        StarMap map = data.map();
        List<StarMap.Place> found = map.suggest(searchField.getText(), 1);
        if (!found.isEmpty()) {
            choose(map.systemsOf(found.getFirst()));
        } else if (!map.isEmpty() && !searchField.getText().isBlank()) {
            Inputs.reject(searchField, "There is no system, constellation or region with this name");
        }
    }

    private StarMapLayer layer() {
        return (StarMapLayer) layerCombo.getSelectedItem();
    }

    @Override
    void onFirstShown() {
        onShown();
    }

    @Override
    void onShown() {
        reloadCharacters();
        showIntel();
        if (data.map().isEmpty()) {
            data.openMap();
        } else {
            data.readMine();
            refreshLive();
            follower.ask();
        }
        loadFleet();
    }

    void startOverlay() {
        overlay.start();
    }

    void closeOverlay() {
        overlay.turn(false);
    }

    StarMapOverlay.Surroundings surroundings() {
        return new OverlaySurroundings();
    }

    private boolean isWatched() {
        return isShowing() || overlay.isShown();
    }

    private void reloadCharacters() {
        if (autopilot.reload()) {
            stations.rebuild();
        }
        follower.reload();
    }

    private void loadFleet() {
        if (isJumpTabOpen()) {
            jumpPane.load();
        }
    }

    private boolean isJumpTabOpen() {
        return moves.isOpen(jumpPane);
    }

    private void tabOpened() {
        jumping = isJumpTabOpen() || jumping && !moves.isOpen(routes.pane());
        loadFleet();
        showRoute();
        showSystem();
    }

    @Override
    void refreshCharacterFilter() {
        reloadCharacters();
        if (isWatched() && !data.map().isEmpty()) {
            data.readMine();
            loadPilots();
            follower.ask();
        }
    }

    @Override
    void onDataUpdated(boolean selectedTab) {
        if ((selectedTab || overlay.isShown()) && !data.map().isEmpty()) {
            data.readMine();
            loadFleet();
        }
    }

    void showAgent(long agentId) {
        wantedAgent = agentId;
        if (!data.map().isEmpty()) {
            findWantedAgent();
        }
    }

    private void findWantedAgent() {
        if (wantedAgent != null) {
            long agentId = wantedAgent;
            wantedAgent = null;
            BackgroundLoader.load(agentGeneration, () -> agentService.find(agentId),
                    found -> found.ifPresent(this::showAgent), "where an agent is");
        }
    }

    private void showAgent(AgentRow agent) {
        StarMap.Station station = agent.stationId() == null ? null
                : data.map().station(agent.stationId()).orElse(null);
        if (station == null) {
            JOptionPane.showMessageDialog(this, agent.agentName() + " isn't on the map, because no stargate leads to "
                    + agent.solarSystemName() + ".", "Map", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        choose(new int[] {data.map().indexOf(station.systemId())});
        stations.open(station.id(), agent.agentId());
    }

    private Optional<List<AgentRow>> agentsAt(List<Long> stationIds) {
        agentImportService.importInBackgroundIfMissing();
        return agentService.atStations(stationIds);
    }

    private void refreshWhileOpen() {
        if (isWatched()) {
            if (data.map().isEmpty()) {
                data.openMap();
            } else {
                refreshLive();
            }
            loadFleet();
        }
    }

    private void refreshLive() {
        data.readLive();
        loadWormholes(() -> {
        });
        loadPilots();
    }

    private void loadWormholes(Runnable next) {
        data.readWormholes(wormholesCheck.isSelected() || routes.usesWormholes(), next);
    }

    private Shortcuts knownShortcuts() {
        return wormholesCheck.isSelected() ? data.shortcuts() : routes.shortcuts();
    }

    private void loadPilots() {
        pilots.locate(charactersCheck.isSelected() || overlay.showsOthers(), this::showPilots);
    }

    private void followAnew() {
        pilots.followAnew();
        followingBegins = follower.followed() != null;
        showPilots();
    }

    private void followed(Located found) {
        Long before = pilots.follow(found);
        if (before != null && found.systemId() != null && !found.systemId().equals(before)) {
            routes.reached(found.character().characterId(), found.systemId());
        }
        showPilots();
        int system = found.systemId() == null ? -1 : data.map().indexOf(found.systemId());
        if (system < 0 || found.systemId().equals(before)) {
            return;
        }
        if (followingBegins) {
            followingBegins = false;
            choose(new int[] {system});
            return;
        }
        if (before != null && selected >= 0 && data.map().system(selected).id() == before) {
            reselect(system);
        }
        moves.fly(new int[] {system});
    }

    private void showPilots() {
        pilots.place(data.map(), charactersCheck.isSelected());
        view.showPilots(pilots.bySystem());
        showSystem();
        showStatus();
        overlay.refresh();
    }

    private void showStatus() {
        if (data.map().isEmpty()) {
            return;
        }
        Live live = data.live();
        List<String> parts = new ArrayList<>();
        if (!live.missing().isEmpty()) {
            parts.add("Couldn't read " + String.join(", ", live.missing()) + " - trying again in a minute");
        } else if (live.countedAt() == null) {
            parts.add("Reading what happens in New Eden...");
        } else {
            parts.add("Kills and jumps of the hour until " + DateUtil.formatEveHour(live.countedAt()) + " EVE");
        }
        if (data.wormholesFailed()) {
            parts.add("Couldn't read the wormholes from EvE-Scout - trying again in a minute");
        }
        parts.addAll(pilots.notes(data.map()));
        statusLabel.setText(String.join("  ·  ", parts));
    }

    private void showLayer() {
        if (data.map().isEmpty()) {
            return;
        }
        StarMapLook look = StarMapLook.of(layer(), data.map(), data.live(), data.mine(), colors);
        view.show(look, data.map());
        layerCombo.setToolTipText(layer().description());
        layerLabel.setText(look.rankingTitle());
        ranking.show(look.ranking());
        showSystem();
        routes.showSteps();
        if (isJumpTabOpen()) {
            jumpPane.show(data.live(), colors);
        }
        overlay.refresh();
    }

    private List<Fact> facts(int system) {
        StarMap map = data.map();
        Instant now = Instant.now();
        long id = map.system(system).id();
        return Stream.of(StarMapFacts.pin(pins.noteOn(id)), StarMapFacts.intel(intel.hostileIn(id), now),
                        StarMapFacts.of(map, system, data.live(), data.mine(), pilots.namesIn(system)),
                        StarMapFacts.wormholes(map, system, knownShortcuts(), now))
                .flatMap(List::stream).toList();
    }

    private List<Fact> factsUnderPointer(int system) {
        return Stream.concat(isJumpTabOpen() ? jumps.distances(system).stream() : Stream.empty(),
                facts(system).stream()).toList();
    }

    private StarMapCard cardOf(Way way) {
        return jumpPane.card(way);
    }

    private void choose(int[] systems) {
        moves.go(() -> {
            if (systems.length == 1) {
                select(systems[0]);
            }
            view.flyTo(systems);
        });
    }

    private void close() {
        if (selected >= 0) {
            moves.close(() -> select(-1));
        }
    }

    private void select(int system) {
        reselect(system);
        if (system >= 0) {
            tabs.setSelectedComponent(systemPane);
        }
    }

    private void reselect(int system) {
        selected = system;
        showSystem();
    }

    private void showSystem() {
        StarMap map = data.map();
        JumpRange range = selected < 0 ? JumpRange.OFF : systemPane.jumpRange();
        BitSet inRange = isJumpTabOpen() || range == JumpRange.OFF ? null
                : JumpPlanner.inRange(map, selected, range.lightYears());
        view.mark(selected, isJumpTabOpen() ? jumps.rings() : inRange);
        rangeButton.setVisible(inRange != null);
        if (inRange != null) {
            rangeButton.setText("Jump range: " + JumpText.range(range.lightYears()) + " from "
                    + map.system(selected).name());
            rangeButton.setToolTipText("The systems with a ring around them are in range of: " + range.ships()
                    + ". Click to turn it off.");
        }
        systemPane.show(map, selected, colors, selected < 0 ? List.of() : facts(selected),
                inRange == null ? 0 : inRange.cardinality(), knownShortcuts());
        if (selected < 0) {
            stations.show("", List.of(), Map.of());
        } else {
            StarSystem shown = map.system(selected);
            stations.show(shown.name(), map.stationsIn(shown.id()), data.mine().stationAssets());
        }
    }

    private void showPins() {
        view.showPins(pins.on(data.map()));
        showSystem();
    }

    private void plan() {
        StarMap map = data.map();
        routes.plan();
        jumps.surroundings(map, Set.copyOf(routes.avoided()), data.live().incursions().stream()
                .flatMap(incursion -> incursion.systemIds().stream()).map(map::indexOf).filter(i -> i >= 0)
                .collect(Collectors.toSet()));
    }

    private void planRoute() {
        plan();
        showRoute();
    }

    private void showRoute() {
        boolean jumpsShown = jumping && (isJumpTabOpen() || !jumps.way().isEmpty());
        Way way = jumpsShown ? jumps.way() : Way.NONE;
        view.showRoute(jumpsShown ? way.gates() : routes.systems(), way.stops(),
                jumpsShown ? jumps.places() : List.of(), Set.copyOf(routes.avoided()));
        view.showShortcuts(wormholesCheck.isSelected() ? data.shortcuts() : Shortcuts.NONE);
        view.offer(isJumpTabOpen() ? jumps.others() : List.of());
        routes.show();
        jumpPane.show(data.live(), colors);
        overlay.refresh();
    }

    private void newJumps(Runnable change) {
        moves.go(() -> {
            changeJumps(change);
            flyToJumps();
        });
    }

    private void changeJumps(Runnable change) {
        int[] before = jumps.focus();
        change.run();
        if (isJumpTabOpen()) {
            showRoute();
            showSystem();
        } else {
            tabs.setSelectedComponent(jumpPane);
        }
        if (!Arrays.equals(before, jumps.focus())) {
            flyToJumps();
        }
    }

    private void flyToJumps() {
        int[] focus = jumps.focus();
        if (focus.length > 0) {
            moves.fly(focus);
        }
    }

    private void sent(long character, List<Long> places, boolean clearOthers) {
        routes.sent(character, places, clearOthers);
        overlay.refresh();
    }

    JPopupMenu menu(int system) {
        return systemActions.menu(system);
    }

    private final class DataListener implements StarMapData.Listener {

        @Override
        public void mapOpened(StarMap before) {
            selected = selected < 0 ? -1 : data.map().indexOf(before.system(selected).id());
            pilots.leaveMap();
            plan();
            showLayer();
            showPins();
            showRoute();
            moves.startAnew();
            data.readMine();
            refreshLive();
            follower.ask();
            findWantedAgent();
            showIntel();
        }

        @Override
        public void liveRead() {
            plan();
            showLayer();
            showStatus();
        }

        @Override
        public void wormholesRead(boolean changed) {
            if (changed) {
                planRoute();
                showSystem();
            }
            showStatus();
        }

        @Override
        public void mineRead() {
            showLayer();
        }
    }

    private final class RoutesPage implements StarMapRoutes.Page {

        @Override
        public void planAgain() {
            planRoute();
        }

        @Override
        public void showSystem() {
            StarMapPanel.this.showSystem();
        }

        @Override
        public void readWormholes(Runnable next) {
            loadWormholes(next);
        }

        @Override
        public void choose(int[] systems) {
            StarMapPanel.this.choose(systems);
        }
    }

    private final class OverlaySurroundings implements StarMapOverlay.Surroundings {

        @Override
        public StarMap map() {
            return data.map();
        }

        @Override
        public StarMapLayer layer() {
            return StarMapPanel.this.layer();
        }

        @Override
        public Live live() {
            return data.live();
        }

        @Override
        public MyData mine() {
            return data.mine();
        }

        @Override
        public Set<Integer> avoided() {
            return Set.copyOf(routes.avoided());
        }

        @Override
        public Set<Integer> hostiles() {
            return intel.systems(data.map());
        }

        @Override
        public int hostileRange() {
            return intel.range();
        }

        @Override
        public List<Integer> way(int from) {
            return routes.way(follower.followed().characterId(), from);
        }

        @Override
        public Shortcuts shortcuts() {
            return routes.shortcuts();
        }

        @Override
        public void forgetWay() {
            routes.forgetGoals();
            overlay.refresh();
        }

        @Override
        public int example() {
            return selected >= 0 ? selected : data.map().indexOf(JITA);
        }

        @Override
        public EveCharacter followed() {
            return follower.followed();
        }

        @Override
        public Located place() {
            return pilots.followed();
        }

        @Override
        public boolean notFound() {
            return pilots.notFound();
        }

        @Override
        public List<Located> everyone() {
            return pilots.located();
        }

        @Override
        public void followSomebody() {
            follower.followSomebody();
        }

        @Override
        public void needed() {
            onShown();
        }

        @Override
        public void warn(String text) {
            JOptionPane.showMessageDialog(StarMapPanel.this, text, "Map", JOptionPane.WARNING_MESSAGE);
        }
    }

    private final class ViewActions implements StarMapView.Listener {

        @Override
        public void selected(int system) {
            if (system < 0) {
                close();
            } else if (!isJumpTabOpen() || !jumpPane.clicked(system)) {
                choose(new int[] {system});
            }
        }

        @Override
        public void wayTaken(Way way) {
            jumpPane.take(way);
        }

        @Override
        public void wholeMapWanted() {
            moves.go(() -> view.flyTo(StarMapCamera.Spot.WHOLE_MAP));
        }

        @Override
        public void backWanted() {
            moves.goBack();
        }

        @Override
        public void forwardWanted() {
            moves.goForward();
        }

        @Override
        public void menuWanted(int system, int x, int y) {
            menu(system).show(view, x, y);
        }
    }

    private final class SystemPage implements StarMapSystemActions.Page {

        @Override
        public void newJumps(Runnable change) {
            StarMapPanel.this.newJumps(change);
        }

        @Override
        public void choose(int[] systems) {
            StarMapPanel.this.choose(systems);
        }

        @Override
        public void showSystem() {
            StarMapPanel.this.showSystem();
        }
    }

    private final class JumpActions implements StarMapJumpPane.Actions {

        @Override
        public List<StarMap.Place> suggest(String text) {
            return data.suggestSystems(text);
        }

        @Override
        public Optional<StarSystem> find(String name) {
            return data.map().find(name);
        }

        @Override
        public void travel(Runnable change) {
            newJumps(change);
        }

        @Override
        public void change(Runnable change) {
            changeJumps(change);
        }

        @Override
        public void arrived(Runnable change) {
            boolean waited = jumps.focus().length == 0;
            change.run();
            showRoute();
            showSystem();
            if (waited && isJumpTabOpen()) {
                flyToJumps();
            }
        }

        @Override
        public void avoid(int system) {
            routes.toggleAvoided(system);
        }

        @Override
        public void choose(int system) {
            StarMapPanel.this.choose(new int[] {system});
        }

        @Override
        public void point(Way way) {
            view.point(way);
        }
    }
}
