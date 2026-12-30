package com.evefarm.ui;

import com.evefarm.model.Shortcuts;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarSystem;
import com.evefarm.service.JumpPlanner.Way;
import com.evefarm.ui.StarMapFacts.Fact;
import com.evefarm.ui.StarMapPins.Pin;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Enlarged;
import com.evefarm.ui.scale.Fonts;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.Sizes;
import com.evefarm.util.Platform;
import com.formdev.flatlaf.ui.FlatUIUtils;
import com.formdev.flatlaf.util.UIScale;

import javax.swing.AbstractAction;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import static com.evefarm.ui.scale.Scale.px;

final class StarMapView extends JComponent {

    interface Listener {

        void selected(int system);

        void wayTaken(Way way);

        void menuWanted(int system, int x, int y);

        void wholeMapWanted();

        void backWanted();

        void forwardWanted();
    }

    record Pilot(String name, Icon portrait) {
    }

    static final int PORTRAIT = 26;
    private static final double HOSTILE_RING = 7;
    static final double CLOSE_UP = 52;
    private static final int FRAME_MILLIS = 8;
    private static final double LONGEST_STEP_MILLIS = 40;
    private static final double WHEEL_ZOOM = 1.3;
    private static final double BUTTON_ZOOM = 1.8;
    private static final int KEY_PAN = 120;
    private static final int DRAG_THRESHOLD = 4;
    private static final double REACH = 14;
    private static final double LINE_REACH = 6;
    private static final int EDGE = 10;
    private static final int BACK_BUTTON = Platform.isLinux() ? 6 : 4;

    private final Enlarged sheet = new Enlarged(this);
    private final StarMapCamera camera = new StarMapCamera();
    private final IntFunction<List<Fact>> facts;
    private final Function<Way, StarMapCard> wayCard;
    private final Listener listener;
    private final Timer animation = new Timer(FRAME_MILLIS, e -> animate());
    private final JPanel zoomButtons = new JPanel(new GridLayout(3, 1));
    private final StarMapNotice notice = new StarMapNotice();
    private StarMap map = new StarMap(List.of(), List.of(), List.of());
    private StarMapLook look;
    private String message = " ";
    private List<Integer> route = List.of();
    private List<Integer> jumps = List.of();
    private List<Integer> stops = List.of();
    private List<Way> others = List.of();
    private Way pointed = Way.NONE;
    private Set<Integer> avoided = Set.of();
    private Shortcuts shortcuts = Shortcuts.NONE;
    private BitSet inRange;
    private Map<Integer, List<Pilot>> pilots = Map.of();
    private Map<Integer, Double> hostiles = Map.of();
    private Map<Integer, Pin> pins = Map.of();
    private int selected = -1;
    private int hovered = -1;
    private boolean emptyClicked;
    private Point2D pointer;
    private Point2D pressed;
    private int clicks;
    private Point2D dragged;
    private long lastFrame;
    private BufferedImage picture;
    private boolean stale = true;

    StarMapView(IntFunction<List<Fact>> facts, Function<Way, StarMapCard> wayCard, Listener listener) {
        this.facts = facts;
        this.wayCard = wayCard;
        this.listener = listener;
        setFocusable(true);
        setOpaque(true);
        Sizes.least(this, 400, 150);
        Sizes.prefer(this, 700, 500);
        addZoomButtons();
        zoomButtons.setVisible(false);
        add(notice);
        addKeys();
        MouseAdapter mouse = new Mouse();
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        Fonts.ofLabels(this);
        Scale.onChange(this, "picture", grown -> {
            camera.enlarge(grown);
            refresh();
        });
    }

    private void addZoomButtons() {
        zoomButtons.setOpaque(false);
        zoomButtons.add(zoomButton("plus", "Zoom in (+)", () -> zoom(BUTTON_ZOOM)));
        zoomButtons.add(zoomButton("minus", "Zoom out (−)", () -> zoom(1 / BUTTON_ZOOM)));
        zoomButtons.add(zoomButton("expand", "Show the whole map (Home)", listener::wholeMapWanted));
        add(zoomButtons);
    }

    private static JButton zoomButton(String icon, String toolTip, Runnable action) {
        JButton button = new JButton(FontAwesome.icon(icon, FontAwesome::neutral, 14));
        button.setToolTipText(toolTip);
        button.setFocusable(false);
        Sizes.prefer(button, 32, 30);
        button.addActionListener(e -> action.run());
        return button;
    }

    private void addKeys() {
        key("RIGHT", () -> pan(-KEY_PAN, 0));
        key("LEFT", () -> pan(KEY_PAN, 0));
        key("DOWN", () -> pan(0, -KEY_PAN));
        key("UP", () -> pan(0, KEY_PAN));
        key("PLUS", () -> zoom(BUTTON_ZOOM));
        key("EQUALS", () -> zoom(BUTTON_ZOOM));
        key("ADD", () -> zoom(BUTTON_ZOOM));
        key("MINUS", () -> zoom(1 / BUTTON_ZOOM));
        key("SUBTRACT", () -> zoom(1 / BUTTON_ZOOM));
        key("HOME", listener::wholeMapWanted);
        key("ESCAPE", () -> listener.selected(-1));
    }

    private void key(String key, Runnable action) {
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key), key);
        getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    @Override
    public void doLayout() {
        int edge = px(EDGE);
        Dimension size = zoomButtons.getPreferredSize();
        zoomButtons.setBounds(getWidth() - size.width - edge, getHeight() - size.height - edge, size.width,
                size.height);
        Dimension wanted = notice.getPreferredSize();
        int width = Math.min(wanted.width, getWidth() - 2 * edge);
        notice.setBounds((getWidth() - width) / 2, edge, width, wanted.height);
    }

    StarMapNotice notice() {
        return notice;
    }

    void show(StarMapLook newLook, StarMap newMap) {
        if (newMap != map) {
            map = newMap;
            selected = -1;
            hovered = -1;
            route = List.of();
            jumps = List.of();
            stops = List.of();
            offer(List.of());
            avoided = Set.of();
            shortcuts = Shortcuts.NONE;
            inRange = null;
            pilots = Map.of();
            hostiles = Map.of();
            pins = Map.of();
            camera.world(map.width(), map.height());
        }
        look = newLook;
        showMessage(null);
        refresh();
    }

    void showMessage(String newMessage) {
        message = newMessage;
        zoomButtons.setVisible(message == null);
        repaint();
    }

    void mark(int newSelected, BitSet newInRange) {
        selected = newSelected;
        inRange = newInRange;
        refresh();
    }

    void showRoute(List<Integer> newRoute, List<Integer> newJumps, List<Integer> newStops,
                   Set<Integer> newAvoided) {
        route = newRoute;
        jumps = newJumps;
        stops = newStops;
        avoided = newAvoided;
        refresh();
    }

    void showShortcuts(Shortcuts newShortcuts) {
        shortcuts = newShortcuts;
        refresh();
    }

    void offer(List<Way> newOthers) {
        others = newOthers;
        point(pointed);
    }

    void point(Way way) {
        pointed = others.contains(way) ? way : Way.NONE;
        showHand();
        refresh();
    }

    void showPilots(Map<Integer, List<Pilot>> newPilots) {
        pilots = newPilots;
        refresh();
    }

    void showPins(Map<Integer, Pin> newPins) {
        pins = newPins;
        refresh();
    }

    void showHostiles(Map<Integer, Double> newHostiles) {
        if (!newHostiles.equals(hostiles)) {
            hostiles = newHostiles;
            repaint();
        }
    }

    StarMapCamera.Spot destination() {
        return camera.destination().inPixels();
    }

    boolean shows(StarMapCamera.Spot spot, int system) {
        return camera.shows(spot.at100(), map.x(system), map.y(system));
    }

    void flyTo(StarMapCamera.Spot spot) {
        camera.resize(sheet.width(), sheet.height());
        camera.flyTo(spot.at100());
        startFlying();
    }

    void flyTo(int[] systems) {
        if (systems.length == 0) {
            return;
        }
        camera.resize(sheet.width(), sheet.height());
        double closest = systems.length > 1 ? CLOSE_UP : Math.max(CLOSE_UP, camera.destination().scale());
        camera.flyToArea(IntStream.of(systems).mapToDouble(map::x).min().orElse(0),
                IntStream.of(systems).mapToDouble(map::y).min().orElse(0),
                IntStream.of(systems).mapToDouble(map::x).max().orElse(0),
                IntStream.of(systems).mapToDouble(map::y).max().orElse(0), closest);
        startFlying();
    }

    private void startFlying() {
        moveTo(null);
        startMoving();
    }

    private void zoom(double factor) {
        zoomAt(sheet.width() / 2, sheet.height() / 2, factor);
    }

    private void zoomAt(double x, double y, double factor) {
        camera.zoomAt(x, y, factor);
        startMoving();
    }

    private void pan(double dx, double dy) {
        camera.pan(dx, dy);
        refresh();
    }

    private void startMoving() {
        if (!isShowing()) {
            camera.finish();
            refresh();
        } else if (!animation.isRunning()) {
            lastFrame = System.nanoTime();
            animation.start();
        }
    }

    private void animate() {
        long now = System.nanoTime();
        camera.step(Math.min(LONGEST_STEP_MILLIS, (now - lastFrame) / 1e6));
        lastFrame = now;
        if (!camera.isMoving()) {
            animation.stop();
        }
        moveTo(pointer);
        refresh();
    }

    private void moveTo(Point2D point) {
        if (point == null && pointer == null) {
            return;
        }
        pointer = point;
        Point2D resting = dragged == null && !camera.isFlying() ? point : null;
        Way way = wayAt(resting);
        int system = way.isEmpty() ? systemAt(resting) : -1;
        if (!way.isEmpty()) {
            repaint();
        }
        if (system != hovered || !way.equals(pointed)) {
            hovered = system;
            pointed = way;
            showHand();
            refresh();
        }
    }

    private void showHand() {
        if (dragged == null) {
            setCursor(hovered < 0 && pointed.isEmpty() ? null : Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
    }

    private void refresh() {
        stale = true;
        repaint();
    }

    private Way wayAt(Point2D point) {
        if (point == null || others.isEmpty()) {
            return Way.NONE;
        }
        int near = systemAt(point);
        boolean onIt = near >= 0 && (point.distance(x(near), y(near)) <= radius(near) + 1 || near == pinAt(point));
        return onIt || touches(new Way(jumps, route), point) ? Way.NONE
                : others.stream().filter(way -> touches(way, point)).findFirst().orElse(Way.NONE);
    }

    private boolean touches(Way way, Point2D point) {
        return new BasicStroke((float) (2 * LINE_REACH)).createStrokedShape(StarMapPainter.line(way, this::x, this::y))
                .contains(point);
    }

    int systemAt(Point2D point) {
        if (point == null || message != null) {
            return -1;
        }
        int pinned = pinAt(point);
        return pinned >= 0 ? pinned : StarMapPainter.nearest(map, camera, point.getX(), point.getY(),
                Math.max(REACH, camera.scale() * 0.45));
    }

    private int pinAt(Point2D point) {
        return pins.keySet().stream().filter(system -> PinMark.area(x(system), y(system) - radius(system)
                - StarMapPainter.PIN_GAP).contains(point)).reduce(-1, (below, above) -> above);
    }

    StarMapCamera camera() {
        return camera;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            if (message != null) {
                paintMessage(g);
                return;
            }
            paintPicture(g);
            UIScale.scaleGraphics(g);
            FlatUIUtils.setRenderingHints(g);
            hostiles.forEach((system, strength) -> paintHostile(g, system, strength));
            ring(g, selected, StarMapPainter.SELECTED_RING, look.colors().foreground());
            ring(g, hovered, 3, look.colors().accent());
            pilots.forEach((system, here) -> paintPilots(g, system, here));
            Rectangle legend = legendArea();
            StarMapLegend.paint(g, look, sheet, legend.x, legend.y);
            Rectangle rings = ringsArea();
            StarMapLegend.paintRings(g, look.colors(), rings(), sheet, rings.x, rings.y);
            paintCard(g);
        } finally {
            g.dispose();
        }
        if (camera.isMoving()) {
            Toolkit.getDefaultToolkit().sync();
        }
    }

    private void paintMessage(Graphics2D g) {
        FlatUIUtils.setRenderingHints(g);
        StarMapColors colors = StarMapColors.ofTheme();
        FontMetrics metrics = getFontMetrics(getFont());
        g.setColor(colors.background());
        g.fillRect(0, 0, getWidth(), getHeight());
        g.setColor(colors.muted());
        g.setFont(getFont());
        g.drawString(message, (getWidth() - metrics.stringWidth(message)) / 2, getHeight() / 2);
    }

    private Rectangle legendArea() {
        Dimension size = StarMapLegend.size(look, sheet);
        return new Rectangle(EDGE, sheet.size().height - size.height - EDGE, size.width, size.height);
    }

    private List<StarMapLook.LegendEntry> rings() {
        return shortcuts.hubs().entrySet().stream().map(hub -> new StarMapLook.LegendEntry(
                look.colors().wormhole(hub.getKey()), hub.getValue())).toList();
    }

    private Rectangle ringsArea() {
        Dimension size = StarMapLegend.ringsSize(rings(), sheet);
        Rectangle legend = legendArea();
        return new Rectangle(EDGE, legend.y - size.height - (legend.height == 0 ? 0 : 6), size.width, size.height);
    }

    private void paintPicture(Graphics2D g) {
        AffineTransform transform = g.getTransform();
        double pixels = Math.max(0.1, transform.getScaleX());
        int width = (int) Math.ceil(getWidth() * pixels);
        int height = (int) Math.ceil(getHeight() * pixels);
        if (width <= 0 || height <= 0) {
            return;
        }
        if (picture == null || picture.getWidth() != width || picture.getHeight() != height) {
            picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            stale = true;
        }
        if (stale) {
            camera.resize(sheet.width(), sheet.height());
            StarMapPainter.Scene scene = new StarMapPainter.Scene(map, look, route, jumps, stops, others, pointed,
                    avoided, shortcuts, inRange, selected, hovered, pilots.keySet(), pins,
                    List.of(legendArea(), ringsArea(), sheet.at(zoomButtons.getBounds())));
            new StarMapPainter(scene, camera, sheet).paint(picture, pixels * Scale.factor());
            stale = false;
        }
        g.setTransform(AffineTransform.getTranslateInstance(Math.round(transform.getTranslateX()),
                Math.round(transform.getTranslateY())));
        g.drawImage(picture, 0, 0, null);
        g.setTransform(transform);
    }

    private double x(int system) {
        return camera.screenX(map.x(system));
    }

    private double y(int system) {
        return camera.screenY(map.y(system));
    }

    private double radius(int system) {
        return StarMapPainter.radius(look, camera.scale(), system);
    }

    private void ring(Graphics2D g, int system, double gap, Color color) {
        if (system < 0) {
            return;
        }
        double radius = radius(system) + gap;
        g.setColor(color);
        g.setStroke(new BasicStroke(2));
        g.draw(new Ellipse2D.Double(x(system) - radius, y(system) - radius, 2 * radius, 2 * radius));
    }

    private void paintHostile(Graphics2D g, int system, double strength) {
        double radius = radius(system) + HOSTILE_RING;
        Ellipse2D circle = new Ellipse2D.Double(x(system) - radius, y(system) - radius, 2 * radius, 2 * radius);
        Color danger = look.colors().danger();
        g.setColor(UiColors.withAlpha(danger, (int) (70 * strength)));
        g.fill(circle);
        g.setColor(UiColors.withAlpha(danger, (int) (90 + 165 * strength)));
        g.setStroke(new BasicStroke(2.5f));
        g.draw(circle);
    }

    private void paintPilots(Graphics2D g, int system, List<Pilot> here) {
        double step = PORTRAIT * 0.7;
        double left = x(system) - (PORTRAIT + step * (here.size() - 1)) / 2;
        double top = y(system) - radius(system) - StarMapPainter.portraitHeight(pins.containsKey(system));
        for (Pilot pilot : here) {
            Ellipse2D circle = new Ellipse2D.Double(left, top, PORTRAIT, PORTRAIT);
            g.setColor(look.colors().card());
            g.fill(circle);
            Graphics2D clipped = (Graphics2D) g.create();
            clipped.clip(circle);
            pilot.portrait().paintIcon(this, clipped, (int) Math.round(left), (int) Math.round(top));
            clipped.dispose();
            g.setColor(look.colors().accent());
            g.setStroke(new BasicStroke(2));
            g.draw(circle);
            left += step;
        }
    }

    private void paintCard(Graphics2D g) {
        if (!pointed.isEmpty() && pointer != null) {
            wayCard.apply(pointed).paint(g, sheet, look.colors(), sheet.at(zoomButtons.getBounds()), pointer.getX(),
                    pointer.getY(), REACH);
        }
        if (hovered < 0 || dragged != null) {
            return;
        }
        StarSystem system = map.system(hovered);
        new StarMapCard(system.name(), system.securityText(), look.colors().security(system.security()),
                system.constellation() + "  ·  " + system.region(), facts.apply(hovered))
                .paint(g, sheet, look.colors(), sheet.at(zoomButtons.getBounds()), x(hovered), y(hovered),
                        radius(hovered) + 14);
    }

    private final class Mouse extends MouseAdapter {

        @Override
        public void mousePressed(MouseEvent e) {
            requestFocusInWindow();
            if (e.getButton() == BACK_BUTTON) {
                listener.backWanted();
            } else if (e.getButton() == BACK_BUTTON + 1) {
                listener.forwardWanted();
            } else {
                pressed = sheet.at(e.getPoint());
                clicks = e.getClickCount();
                maybeMenu(e);
            }
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            boolean click = dragged == null && pressed != null && SwingUtilities.isLeftMouseButton(e)
                    && !e.isPopupTrigger();
            if (dragged != null) {
                setCursor(null);
            }
            pressed = null;
            dragged = null;
            maybeMenu(e);
            Point2D point = sheet.at(e.getPoint());
            moveTo(contains(e.getPoint()) ? point : null);
            if (click && clicks == 1) {
                Way way = wayAt(point);
                int system = systemAt(point);
                emptyClicked = way.isEmpty() && system < 0;
                if (way.isEmpty()) {
                    listener.selected(system);
                } else {
                    listener.wayTaken(way);
                }
            } else if (click && clicks == 2 && emptyClicked) {
                zoomAt(point.getX(), point.getY(), BUTTON_ZOOM);
            }
        }

        private void maybeMenu(MouseEvent e) {
            int system = systemAt(sheet.at(e.getPoint()));
            if (e.isPopupTrigger() && e.getButton() <= MouseEvent.BUTTON3 && system >= 0) {
                pressed = null;
                listener.menuWanted(system, e.getX(), e.getY());
            }
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            Point2D point = sheet.at(e.getPoint());
            if (pressed == null || !SwingUtilities.isLeftMouseButton(e)
                    || dragged == null && pressed.distance(point) < DRAG_THRESHOLD) {
                return;
            }
            Point2D from = dragged == null ? pressed : dragged;
            dragged = point;
            hovered = -1;
            pointed = Way.NONE;
            setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
            pan(point.getX() - from.getX(), point.getY() - from.getY());
        }

        @Override
        public void mouseMoved(MouseEvent e) {
            moveTo(sheet.at(e.getPoint()));
        }

        @Override
        public void mouseExited(MouseEvent e) {
            emptyClicked = false;
            if (dragged == null) {
                moveTo(null);
            }
        }

        @Override
        public void mouseWheelMoved(MouseWheelEvent e) {
            Point2D point = sheet.at(e.getPoint());
            zoomAt(point.getX(), point.getY(), Math.pow(WHEEL_ZOOM, -e.getPreciseWheelRotation()));
        }
    }
}
