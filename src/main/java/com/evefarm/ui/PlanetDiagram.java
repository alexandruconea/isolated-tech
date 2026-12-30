package com.evefarm.ui;

import com.evefarm.model.PlanetSchematic;
import com.evefarm.model.PlanetTier;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetScheme;
import com.evefarm.service.PlanetScheme.Item;
import com.evefarm.service.PlanetScheme.Kind;
import com.evefarm.service.PlanetScheme.Link;
import com.evefarm.service.PlanetScheme.Node;
import com.evefarm.service.PlanetsThere;
import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Fonts;
import com.evefarm.ui.scale.Scale;
import com.evefarm.util.Text;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicGraphicsUtils;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.CubicCurve2D;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.evefarm.ui.scale.Scale.px;

final class PlanetDiagram extends JComponent implements Scrollable {

    static final int BLUE = StarMapColors.BLUE;
    static final int ORANGE = StarMapColors.ORANGE;
    static final int RED = StarMapColors.RED;
    private static final int PICTURE = 18;
    private static final int PADDING = 6;
    private static final int SCROLL_STEP = 24;
    private static final List<String> WIDEST_AMOUNTS = List.of("99", "3,000", "40", "40", "10", "1");
    private static final float FADED = 0.3f;

    interface Listener {

        void shown(Node node, boolean kept);

        void wanted(int typeId);
    }

    private enum Role {
        SOURCE(BLUE), MISSING(RED), USE(ORANGE);

        private final int hue;

        Role(int hue) {
            this.hue = hue;
        }
    }

    private record Look(Color fill, Color edge, Color text, float picture) {
    }

    private final transient ItemIconService icons;
    private final transient Listener listener;
    private transient StarMapColors colors = StarMapColors.ofTheme();
    private transient PlanetChains chains;
    private transient PlanetScheme scheme;
    private transient PlanetsThere there;
    private transient Set<Node> gone = Set.of();
    private final transient Map<Node, Role> roles = new HashMap<>();
    private transient Node pointed;
    private transient Node kept;
    private transient PlanetDiagramPlaces places;
    private int[] wantedWidths = {};

    PlanetDiagram(ItemIconService icons, Listener listener) {
        this.icons = icons;
        this.listener = listener;
        Fonts.ofLabels(this);
        Scale.onChange(this, "columns", grown -> measure());
        setForeground(colors.foreground());
        setFocusable(true);
        setToolTipText("");
        MouseAdapter mouse = new Mouse();
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ESCAPE"), "forget");
        getActionMap().put("forget", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                keep(null);
            }
        });
    }

    void show(PlanetScheme newScheme, PlanetChains newChains, PlanetsThere newThere) {
        scheme = newScheme;
        chains = newChains;
        there = newThere;
        gone = there == null ? Set.of() : scheme.columns().stream().flatMap(List::stream)
                .filter(node -> !isThere(node)).collect(Collectors.toSet());
        measure();
        focus(pointed, kept);
    }

    private void measure() {
        wantedWidths = scheme == null ? new int[0] : IntStream.range(0, scheme.columns().size())
                .map(column -> widest(scheme.columns().get(column), WIDEST_AMOUNTS.get(column))).toArray();
        places = null;
        revalidate();
    }

    private boolean isThere(Node node) {
        return switch (node) {
            case Kind(var type) -> !there.of(type).isEmpty();
            case Item(int typeId) -> there.canMake(chains, typeId);
        };
    }

    private int widest(List<Node> column, String amount) {
        FontMetrics metrics = getFontMetrics(getFont());
        return column.stream().mapToInt(node -> metrics.stringWidth(name(node))).max().orElse(0)
                + metrics.stringWidth(amount) + px(PICTURE) + 4 * px(PADDING);
    }

    String name(Node node) {
        return switch (node) {
            case Kind(var type) -> type.toString();
            case Item(int typeId) -> chains.name(typeId);
        };
    }

    Node shown() {
        return kept != null ? kept : pointed;
    }

    void keep(Node node) {
        focus(pointed, node);
        if (node != null) {
            scrollRectToVisible(places().nodes().get(node));
        }
    }

    private void focus(Node newPointed, Node newKept) {
        pointed = newPointed;
        kept = newKept;
        Node shown = shown();
        roles.clear();
        if (shown != null) {
            Set<Node> madeFrom = scheme.madeFrom(shown);
            madeFrom.stream().filter(Item.class::isInstance)
                    .forEach(item -> roles.put(item, gone.contains(item) ? Role.MISSING : Role.SOURCE));
            madeFrom.stream().filter(Kind.class::isInstance).map(Kind.class::cast)
                    .filter(kind -> !gone.contains(kind) || hasMissing(kind))
                    .forEach(kind -> roles.put(kind, gone.contains(kind) ? Role.MISSING : Role.SOURCE));
            scheme.goesInto(shown).forEach(node -> roles.put(node, Role.USE));
        }
        listener.shown(shown, kept != null);
        repaint();
    }

    private boolean hasMissing(Kind kind) {
        return kind.type().resources().stream().map(Item::new)
                .anyMatch(raw -> gone.contains(raw) && (roles.containsKey(raw) || raw.equals(shown())));
    }

    PlanetDiagramPlaces places() {
        if (places == null) {
            places = PlanetDiagramPlaces.of(scheme.columns(), wantedWidths, getWidth(), getHeight());
        }
        return places;
    }

    @Override
    public void doLayout() {
        places = null;
    }

    @Override
    public Dimension getPreferredSize() {
        return scheme == null ? new Dimension() : PlanetDiagramPlaces.least(scheme.columns(), wantedWidths);
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        Node node = nodeAt(event);
        return node == null || node.equals(shown()) ? null : name(node);
    }

    private Node nodeAt(MouseEvent event) {
        return scheme == null ? null : places().at(event.getPoint());
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (scheme == null) {
            return;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        g.setFont(getFont());
        paintHeads(g);
        scheme.links().stream().filter(link -> role(link) == null).forEach(link -> paint(g, link));
        scheme.links().stream().filter(link -> role(link) != null).forEach(link -> paint(g, link));
        places().nodes().forEach((node, place) -> paint(g, node, place));
        g.dispose();
    }

    private Color faded(Color color, double share) {
        return UiColors.blend(color, colors.card(), share);
    }

    private void paintHeads(Graphics2D g) {
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(colors.muted());
        for (int column = 0; column < places().heads().size(); column++) {
            Rectangle head = places().heads().get(column);
            String title = column == 0 ? "Planets"
                    : PlanetTier.values()[column - 1] + "  ·  " + PlanetTier.values()[column - 1].description();
            text(g, metrics, title, head.x, head, head.width);
        }
    }

    private void text(Graphics2D g, FontMetrics metrics, String text, int x, Rectangle in, int room) {
        BasicGraphicsUtils.drawString(this, g, BasicGraphicsUtils.getClippedString(this, metrics, text, room), x,
                in.y + (in.height + metrics.getAscent() - metrics.getDescent()) / 2f);
    }

    private Role role(Link link) {
        Role from = roles.get(link.from());
        Role to = roles.get(link.to());
        if (to == Role.USE) {
            return from == Role.USE || link.from().equals(shown()) ? to : null;
        }
        boolean isSource = from != null && from != Role.USE && (to != null || link.to().equals(shown()));
        return isSource && (from == Role.SOURCE || gone.contains(link.to())) ? from : null;
    }

    private void paint(Graphics2D g, Link link) {
        Rectangle from = places().nodes().get(link.from());
        Rectangle to = places().nodes().get(link.to());
        double left = from.getMaxX();
        double middle = (left + to.x) / 2;
        Node shown = shown();
        Role role = role(link);
        if (role != null) {
            boolean next = link.from().equals(shown) || link.to().equals(shown);
            g.setColor(faded(colors.hue(role.hue), next ? 0.95 : 0.55));
            g.setStroke(new BasicStroke(px(next ? 2f : 1.4f)));
        } else {
            boolean away = shown != null || gone.contains(link.from()) || gone.contains(link.to());
            g.setColor(faded(colors.foreground(), away ? 0.06 : 0.17));
            g.setStroke(new BasicStroke(px(1f)));
        }
        g.draw(new CubicCurve2D.Double(left, from.getCenterY(), middle, from.getCenterY(), middle, to.getCenterY(),
                to.x, to.getCenterY()));
    }

    private Look look(Node node) {
        Node shown = shown();
        boolean away = gone.contains(node);
        if (node.equals(shown)) {
            return new Look(faded(colors.accent(), 0.3), colors.accent(), colors.foreground(), 1);
        }
        Role role = roles.get(node);
        if (role != null) {
            Color hue = colors.hue(role.hue);
            return role == Role.USE && away
                    ? new Look(faded(hue, 0.08), faded(hue, 0.25), colors.muted(), 0.6f)
                    : new Look(faded(hue, 0.22), faded(hue, 0.6), colors.foreground(), 1);
        }
        return shown != null || away ? new Look(null, null, faded(colors.foreground(), 0.38), FADED)
                : new Look(faded(colors.foreground(), 0.06), null, colors.foreground(), 1);
    }

    private void paint(Graphics2D g, Node node, Rectangle place) {
        Look look = look(node);
        if (look.fill() != null) {
            g.setColor(look.fill());
            g.fill(Shapes.box(place.x, place.y, place.width, place.height, PADDING));
        }
        if (look.edge() != null) {
            g.setColor(look.edge());
            g.setStroke(Shapes.thinLine());
            g.draw(Shapes.edge(place.x, place.y, place.width, place.height, PADDING));
        }
        Graphics2D picture = (Graphics2D) g.create();
        picture.setComposite(AlphaComposite.SrcOver.derive(look.picture()));
        icons.liveImage(EveImage.item(pictureId(node)), PICTURE).paintIcon(this, picture, place.x + px(PADDING),
                place.y + (place.height - px(PICTURE)) / 2);
        picture.dispose();
        FontMetrics metrics = g.getFontMetrics();
        String amount = amount(node);
        int right = place.x + place.width - px(PADDING) - metrics.stringWidth(amount);
        int left = place.x + px(PICTURE) + 2 * px(PADDING);
        g.setColor(look.text());
        text(g, metrics, name(node), left, place, right - left - (amount.isEmpty() ? 0 : px(PADDING)));
        g.setColor(faded(look.text(), 0.7));
        text(g, metrics, amount, right, place, place.width);
    }

    private static int pictureId(Node node) {
        return switch (node) {
            case Kind(var type) -> type.typeId();
            case Item(int typeId) -> typeId;
        };
    }

    private String amount(Node node) {
        if (node instanceof Kind(var type)) {
            int count = there == null ? 0 : there.of(type).size();
            return count == 0 ? "" : String.valueOf(count);
        }
        if (!(shown() instanceof Item(int shownId)) || chains.recipe(shownId) == null) {
            return "";
        }
        PlanetSchematic recipe = chains.recipe(shownId);
        int typeId = ((Item) node).typeId();
        return typeId == shownId ? Text.count(recipe.outputQuantity())
                : recipe.inputs().containsKey(typeId) ? Text.count(recipe.inputs().get(typeId)) : "";
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
        return px(SCROLL_STEP);
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
        return Math.max(px(SCROLL_STEP), visible.height - px(SCROLL_STEP));
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return getParent() instanceof JViewport viewport && viewport.getWidth() >= getPreferredSize().width;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return getParent() instanceof JViewport viewport && viewport.getHeight() >= getPreferredSize().height;
    }

    private final class Mouse extends MouseAdapter {

        @Override
        public void mouseMoved(MouseEvent e) {
            point(nodeAt(e));
        }

        @Override
        public void mouseExited(MouseEvent e) {
            point(null);
        }

        private void point(Node node) {
            setCursor(node == null ? null : Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            if (!Objects.equals(node, pointed)) {
                focus(node, kept);
            }
        }

        @Override
        public void mousePressed(MouseEvent e) {
            requestFocusInWindow();
            if (scheme == null || !SwingUtilities.isLeftMouseButton(e)) {
                return;
            }
            Node node = nodeAt(e);
            if (e.getClickCount() == 1) {
                focus(node, Objects.equals(node, kept) ? null : node);
            } else if (e.getClickCount() == 2 && node instanceof Item(int typeId) && chains.recipe(typeId) != null) {
                focus(node, node);
                listener.wanted(typeId);
            }
        }
    }
}
