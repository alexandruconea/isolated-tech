package com.evefarm.ui;

import com.evefarm.ui.StarMapHistory.Place;
import com.evefarm.ui.base.ButtonSizing;
import com.evefarm.ui.base.Icons;

import javax.swing.AbstractAction;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.KeyStroke;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

final class StarMapMoves {

    private final StarMapData data;
    private final StarMapView view;
    private final JTabbedPane tabs;
    private final IntSupplier selected;
    private final IntConsumer reselect;
    private final JButton backButton = wayButton(Icons.PREVIOUS);
    private final JButton forwardButton = wayButton(Icons.NEXT);
    private final StarMapHistory history = new StarMapHistory();
    private StarMapCamera.Spot arrival = StarMapCamera.Spot.WHOLE_MAP;

    StarMapMoves(StarMapData data, StarMapView view, JTabbedPane tabs, IntSupplier selected, IntConsumer reselect) {
        this.data = data;
        this.view = view;
        this.tabs = tabs;
        this.selected = selected;
        this.reselect = reselect;
        showWays();
    }

    private static JButton wayButton(Icon icon) {
        JButton button = new JButton(icon);
        button.putClientProperty("JButton.buttonType", "toolBarButton");
        button.setFocusable(false);
        return button;
    }

    JPanel buttons() {
        return ButtonSizing.row(2, backButton, forwardButton);
    }

    void listen(JComponent page) {
        way(page, backButton, KeyEvent.VK_LEFT, this::goBack);
        way(page, forwardButton, KeyEvent.VK_RIGHT, this::goForward);
    }

    private static void way(JComponent page, JButton button, int key, Runnable move) {
        button.addActionListener(e -> move.run());
        KeyStroke stroke = KeyStroke.getKeyStroke(key, InputEvent.ALT_DOWN_MASK);
        page.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(stroke, stroke);
        page.getActionMap().put(stroke, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                move.run();
            }
        });
    }

    boolean isOpen(Component pane) {
        return tabs.getSelectedComponent() == pane;
    }

    void open(Component pane) {
        tabs.setSelectedComponent(pane);
    }

    void fly(int[] systems) {
        view.flyTo(systems);
        arrival = view.destination();
    }

    void go(Runnable move) {
        Place from = here();
        move.run();
        arrival = view.destination();
        history.moved(from, here());
        showWays();
    }

    void close(Runnable move) {
        history.closed(here());
        move.run();
        showWays();
    }

    void startAnew() {
        arrival = view.destination();
        history.clear();
        showWays();
    }

    private Place here() {
        StarMapCamera.Spot spot = view.destination();
        int system = selected.getAsInt();
        return new Place(system, system < 0 || view.shows(spot, system) ? spot : arrival, tabs.getSelectedIndex());
    }

    void goBack() {
        if (history.previous() != null) {
            goTo(history.back(here()));
        }
    }

    void goForward() {
        if (history.next() != null) {
            goTo(history.forward(here()));
        }
    }

    private void goTo(Place place) {
        reselect.accept(place.system());
        view.flyTo(place.spot());
        arrival = place.spot();
        tabs.setSelectedIndex(place.tab());
        showWays();
    }

    private void showWays() {
        showWay(backButton, "Back", history.previous(), "Alt+Left");
        showWay(forwardButton, "Forward", history.next(), "Alt+Right");
    }

    private void showWay(JButton button, String way, Place place, String keys) {
        button.setEnabled(place != null);
        button.setToolTipText(way + (place == null || place.system() < 0 ? ""
                : " to " + data.map().system(place.system()).name()) + " (" + keys + ")");
    }
}
