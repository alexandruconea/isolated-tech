package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.Shortcuts;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarSystem;
import com.evefarm.service.RoutePlanner;
import com.evefarm.service.RoutePlanner.Preference;
import com.evefarm.ui.base.FontAwesome;

import javax.swing.JButton;
import javax.swing.JComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class StarMapRoutes {

    interface Page {

        void planAgain();

        void showSystem();

        void readWormholes(Runnable next);

        void choose(int[] systems);
    }

    private final StarMapData data;
    private final StarMapMoves moves;
    private final StarMapAutopilot autopilot;
    private final SettingsDao settingsDao;
    private final StarMapColors colors;
    private final Page page;
    private final StarMapRoute route = new StarMapRoute();
    private final StarMapGoals goals = new StarMapGoals();
    private final StarMapRoutePane pane = new StarMapRoutePane(new RouteActions());
    private final JButton avoidButton = new JButton("Avoid", FontAwesome.icon("ban", FontAwesome::neutral, 14));
    private final StarMapAvoidedPane avoidedPane = new StarMapAvoidedPane(new AvoidActions());
    private final Popover avoidMenu = new Popover(avoidButton, avoidedPane);

    StarMapRoutes(StarMapData data, StarMapMoves moves, StarMapAutopilot autopilot, SettingsDao settingsDao,
                  StarMapColors colors, Page page) {
        this.data = data;
        this.moves = moves;
        this.autopilot = autopilot;
        this.settingsDao = settingsDao;
        this.colors = colors;
        this.page = page;
        avoidButton.setToolTipText("See and change the systems your routes avoid");
        avoidButton.setFocusable(false);
        avoidButton.addActionListener(e -> {
            avoidMenu.toggle();
            avoidedPane.startTyping();
        });
        settingsDao.getEnum(SettingsDao.STAR_MAP_ROUTE, Preference.class).ifPresent(route::prefer);
        savedIds(SettingsDao.STAR_MAP_AVOIDED).forEach(route::avoid);
        savedIds(SettingsDao.STAR_MAP_ROUTE_HUBS).forEach(hub -> route.use(hub, true));
    }

    private Stream<Long> savedIds(String key) {
        return Arrays.stream(settingsDao.getOrDefault(key, "").split(",")).filter(id -> id.matches("\\d{1,18}"))
                .map(Long::valueOf);
    }

    private void saveIds(String key, Set<Long> ids) {
        settingsDao.set(key, ids.stream().map(String::valueOf).collect(Collectors.joining(",")));
    }

    JButton avoidButton() {
        return avoidButton;
    }

    StarMapRoutePane pane() {
        return pane;
    }

    List<Integer> systems() {
        return route.systems();
    }

    Shortcuts shortcuts() {
        return route.shortcuts();
    }

    boolean usesWormholes() {
        return !route.hubs().isEmpty();
    }

    boolean avoids(long system) {
        return route.avoided().contains(system);
    }

    List<Integer> avoided() {
        return route.avoided().stream().map(data.map()::indexOf).filter(i -> i >= 0).toList();
    }

    void plan() {
        route.plan(data.map(), data.wormholes());
    }

    void show() {
        List<Integer> avoided = avoided();
        pane.show(data.map(), route, data.live(), colors);
        avoidedPane.show(data.map(), avoided, colors);
        avoidButton.setText(avoided.isEmpty() ? "Avoid" : "Avoid (" + avoided.size() + ")");
    }

    void showSteps() {
        pane.showSteps(data.map(), route, data.live(), colors);
    }

    void leaveFrom(StarSystem system) {
        newRoute(() -> route.leaveFrom(system));
    }

    void goTo(StarSystem system) {
        newRoute(() -> route.goTo(system));
    }

    private void newRoute(Runnable change) {
        moves.go(() -> changeRoute(change));
    }

    private void changeRoute(Runnable change) {
        change.run();
        goals.planned(route.to() == null ? null : route.to().id());
        page.planAgain();
        flyToRoute();
        moves.open(pane);
    }

    private void flyToRoute() {
        if (!route.systems().isEmpty()) {
            moves.fly(route.systems().stream().mapToInt(Integer::intValue).toArray());
        }
    }

    void clear() {
        route.clear();
        route.stopAvoidingAll();
        goals.planned(null);
        avoidedChanged();
    }

    void toggleAvoided(int system) {
        long id = data.map().system(system).id();
        if (avoids(id)) {
            route.stopAvoiding(id);
        } else {
            route.avoid(id);
        }
        avoidedChanged();
    }

    private void avoidedChanged() {
        saveIds(SettingsDao.STAR_MAP_AVOIDED, route.avoided());
        page.planAgain();
        page.showSystem();
    }

    void sent(long character, List<Long> places, boolean clearOthers) {
        goals.sent(character, places.stream().map(place -> data.map().station(place)
                .map(StarMap.Station::systemId).orElse(place)).toList(), clearOthers);
    }

    void reached(long character, long system) {
        goals.reached(character, system);
    }

    void forgetGoals() {
        goals.forget();
    }

    List<Integer> way(long character, int from) {
        List<Integer> way = new ArrayList<>(List.of(from));
        for (long goal : goals.of(character)) {
            List<Integer> leg = RoutePlanner.route(data.map(), data.map().system(way.getLast()).id(), goal,
                    route.preference(), route.avoided(), route.shortcuts());
            way.addAll(leg.subList(Math.min(1, leg.size()), leg.size()));
        }
        return way.size() > 1 ? way : List.of();
    }

    private final class AvoidActions implements StarMapAvoidedPane.Actions {

        @Override
        public List<StarMap.Place> suggest(String text) {
            return data.suggestSystems(text);
        }

        @Override
        public boolean avoid(String name) {
            Optional<StarSystem> found = data.map().find(name);
            found.ifPresent(system -> {
                route.avoid(system.id());
                avoidedChanged();
            });
            return found.isPresent();
        }

        @Override
        public void stopAvoiding(int[] systems) {
            for (int system : systems) {
                route.stopAvoiding(data.map().system(system).id());
            }
            avoidedChanged();
        }

        @Override
        public void stopAvoidingAll() {
            route.stopAvoidingAll();
            avoidedChanged();
        }

        @Override
        public void choose(int[] systems) {
            avoidMenu.close();
            page.choose(systems);
        }
    }

    private final class RouteActions implements StarMapRoutePane.Actions {

        @Override
        public List<StarMap.Place> suggest(String text) {
            return data.suggestSystems(text);
        }

        @Override
        public boolean isSystem(String name) {
            return data.map().find(name).isPresent();
        }

        @Override
        public void routeTyped(String from, String to) {
            StarSystem start = data.map().find(from).orElse(null);
            StarSystem end = data.map().find(to).orElse(null);
            if (!Objects.equals(start, route.from()) || !Objects.equals(end, route.to())) {
                newRoute(() -> {
                    route.leaveFrom(start);
                    route.goTo(end);
                });
            }
        }

        @Override
        public void preferred(Preference preference) {
            settingsDao.set(SettingsDao.STAR_MAP_ROUTE, preference.name());
            changeRoute(() -> route.prefer(preference));
        }

        @Override
        public void use(long hub, boolean used) {
            List<Integer> before = route.systems();
            route.use(hub, used);
            saveIds(SettingsDao.STAR_MAP_ROUTE_HUBS, route.hubs());
            page.planAgain();
            page.showSystem();
            page.readWormholes(() -> {
                if (!before.equals(route.systems()) && moves.isOpen(pane)) {
                    flyToRoute();
                }
            });
        }

        @Override
        public void swap() {
            changeRoute(route::swap);
        }

        @Override
        public void clear() {
            changeRoute(route::clear);
        }

        @Override
        public void setInGame(JComponent button) {
            autopilot.setRoute(button, route.systems().stream().map(data.map()::system).toList());
        }

        @Override
        public void stopAvoidingAll() {
            route.stopAvoidingAll();
            avoidedChanged();
        }

        @Override
        public void choose(int[] systems) {
            page.choose(systems);
        }
    }
}
