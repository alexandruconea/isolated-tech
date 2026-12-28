package com.evefarm.ui;

import com.evefarm.model.StarSystem;
import com.evefarm.ui.base.ClipboardText;
import com.evefarm.util.Browser;

import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import java.awt.Component;

final class StarMapSystemActions implements StarMapSystemPane.Actions {

    interface Page {

        void newJumps(Runnable change);

        void choose(int[] systems);

        void showSystem();
    }

    private final Component near;
    private final StarMapData data;
    private final StarMapAutopilot autopilot;
    private final StarMapRoutes routes;
    private final StarMapJumps jumps;
    private final StarMapPins pins;
    private final Page page;

    StarMapSystemActions(Component near, StarMapData data, StarMapAutopilot autopilot, StarMapRoutes routes,
                         StarMapJumps jumps, StarMapPins pins, Page page) {
        this.near = near;
        this.data = data;
        this.autopilot = autopilot;
        this.routes = routes;
        this.jumps = jumps;
        this.pins = pins;
        this.page = page;
    }

    JPopupMenu menu(int system) {
        JPopupMenu menu = new JPopupMenu();
        StarSystem clicked = data.map().system(system);
        JMenuItem title = new JMenuItem(clicked.name());
        title.setEnabled(false);
        menu.add(title);
        menu.addSeparator();
        menu.add(autopilot.destinationItem(clicked.id(), clicked.name()));
        menu.add(autopilot.waypointItem(clicked.id(), clicked.name()));
        menu.addSeparator();
        item(menu, "Route From Here", () -> routes.leaveFrom(clicked));
        item(menu, "Route To Here", () -> routes.goTo(clicked));
        item(menu, avoids(system) ? "Stop Avoiding on Routes" : "Avoid on Routes", () -> avoid(system));
        menu.addSeparator();
        item(menu, "Jump From Here", () -> page.newJumps(() -> jumps.travel(clicked, jumps.to())));
        item(menu, "Jump To Here", () -> page.newJumps(() -> jumps.travel(jumps.from(), clicked)));
        item(menu, "Jump Through Here", () -> page.newJumps(() -> jumps.goThrough(clicked)))
                .setEnabled(jumps.canGoThrough(clicked));
        menu.addSeparator();
        item(menu, isPinned(system) ? "Change Pin..." : "Pin Here...", () -> pin(system));
        if (isPinned(system)) {
            item(menu, "Remove Pin", () -> pins.remove(clicked.id()));
        }
        menu.addSeparator();
        item(menu, "Copy Name", () -> ClipboardText.copy(near, clicked.name()));
        item(menu, "Open on zKillboard", () -> zkillboard(system));
        item(menu, "Open on Dotlan", () -> dotlan(system));
        return menu;
    }

    private static JMenuItem item(JPopupMenu menu, String text, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(e -> action.run());
        return menu.add(item);
    }

    @Override
    public void setDestination(JComponent button, int system) {
        StarSystem wanted = data.map().system(system);
        autopilot.setDestination(button, wanted.id(), wanted.name());
    }

    @Override
    public void addWaypoint(JComponent button, int system) {
        StarSystem wanted = data.map().system(system);
        autopilot.addWaypoint(button, wanted.id(), wanted.name());
    }

    @Override
    public void routeFrom(int system) {
        routes.leaveFrom(data.map().system(system));
    }

    @Override
    public void routeTo(int system) {
        routes.goTo(data.map().system(system));
    }

    @Override
    public void jumpFrom(int system) {
        page.newJumps(() -> jumps.travel(data.map().system(system), jumps.to()));
    }

    @Override
    public void jumpTo(int system) {
        page.newJumps(() -> jumps.travel(jumps.from(), data.map().system(system)));
    }

    @Override
    public void avoid(int system) {
        routes.toggleAvoided(system);
    }

    @Override
    public boolean avoids(int system) {
        return routes.avoids(data.map().system(system).id());
    }

    @Override
    public void pin(int system) {
        pins.ask(data.map().system(system));
    }

    @Override
    public boolean isPinned(int system) {
        return pins.isPinned(data.map().system(system).id());
    }

    @Override
    public void zkillboard(int system) {
        StarSystem shown = data.map().system(system);
        open(ZkillboardLink.system(shown.name(), shown.id()).url());
    }

    @Override
    public void dotlan(int system) {
        open("https://evemaps.dotlan.net/system/" + data.map().system(system).name().replace(' ', '_'));
    }

    private void open(String url) {
        try {
            Browser.open(url);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(near, "Couldn't open the browser:\n" + url, "Map",
                    JOptionPane.WARNING_MESSAGE);
        }
    }

    @Override
    public void choose(int[] systems) {
        page.choose(systems);
    }

    @Override
    public void jumpRangeChanged() {
        page.showSystem();
    }
}
