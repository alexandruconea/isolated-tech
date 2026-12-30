package com.evefarm.ui;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.model.PlanetTemplate.Place;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetTemplateEdit;
import com.evefarm.service.PlanetTemplateLinks;
import com.evefarm.service.PlanetTemplateWork;
import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Fonts;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.Sizes;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.evefarm.ui.scale.Scale.px;

// where the buildings of a template are placed, moved and chosen
final class PlanetTemplateCanvas extends JComponent {

    private static final double SHARE_OF_THE_GAP = 0.76;
    private static final double SMALLEST = 22;
    private static final double LARGEST = 46;
    private static final int EDGE = 40;
    private static final int FAR_ENOUGH = 4;
    private static final double WHEEL_ZOOM = 1.15;
    private static final int BADGE_PADDING = 4;
    private static final float GHOST = 0.65f;

    interface Listener {

        void placed(PlanetBuilding kind, Place wanted);

        void moved(int building, Place wanted);

        void removed(Set<Integer> buildings);

        void chosen(Set<Integer> buildings);
    }

    private record Ghost(PlanetBuilding kind, int picture, Integer moved, Place place) {
    }

    private final transient Listener listener;
    private final transient PlanetTemplateEdit edit;
    private final transient PlanetChains chains;
    private final transient PlanetTemplatePainter painter;
    private final transient PlanetTemplateView view = new PlanetTemplateView();
    private transient PlanetTemplateWork work;
    private transient Set<Integer> notWorking = Set.of();
    private final transient Set<Integer> chosen = new TreeSet<>();
    private transient PlanetTemplateLinks links;
    private int pointed = -1;
    private transient Link pointedLink;
    private transient Ghost ghost;
    private Rectangle frame;
    private boolean isLookedAround;

    PlanetTemplateCanvas(ItemIconService icons, PlanetChains chains, PlanetTemplateEdit edit, Listener listener) {
        this.chains = chains;
        this.edit = edit;
        this.listener = listener;
        painter = new PlanetTemplatePainter(this, icons);
        Fonts.ofLabels(this);
        Scale.onChange(this, "view", view::grow);
        Sizes.prefer(this, 560, 380);
        Sizes.least(this, 260, 160);
        setFocusable(true);
        setToolTipText("");
        MouseAdapter mouse = new Mouse();
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        key("DELETE", this::removeChosen);
        key("BACK_SPACE", this::removeChosen);
        key("ctrl A", () -> choose(all()));
        key("HOME", this::showAll);
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ESCAPE"), "forget");
        getActionMap().put("forget", new AbstractAction() {
            @Override
            public boolean isEnabled() {
                return !chosen.isEmpty();
            }

            @Override
            public void actionPerformed(ActionEvent e) {
                choose(Set.of());
            }
        });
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

    void show(PlanetTemplateWork newWork, PlanetTemplateLinks newLinks, Collection<Integer> newChosen) {
        boolean isFirst = work == null;
        work = newWork;
        links = newLinks;
        notWorking = work.notWorking();
        chosen.clear();
        chosen.addAll(newChosen);
        pointed = -1;
        pointedLink = null;
        ghost = null;
        painter.readTheme();
        if (isFirst || !isLookedAround
                && !buildings().stream().allMatch(building -> view.shows(building.place(), px(EDGE) / 2.0))) {
            view.fit(buildings(), px(EDGE));
        }
        repaint();
    }

    void reveal(int building) {
        if (!view.shows(buildings().get(building).place(), px(EDGE) / 2.0)) {
            showAll();
        }
    }

    private void showAll() {
        isLookedAround = false;
        view.fit(buildings(), px(EDGE));
        repaint();
    }

    private List<Building> buildings() {
        return work.template().buildings();
    }

    private Set<Integer> all() {
        return IntStream.range(0, buildings().size()).boxed().collect(Collectors.toSet());
    }

    Set<Integer> chosen() {
        return Set.copyOf(chosen);
    }

    private void choose(Set<Integer> newChosen) {
        if (!chosen.equals(newChosen)) {
            chosen.clear();
            chosen.addAll(newChosen);
            listener.chosen(chosen());
            repaint();
        }
    }

    private void removeChosen() {
        if (!chosen.isEmpty()) {
            listener.removed(chosen());
        }
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        super.setBounds(x, y, width, height);
        view.resize(width, height);
        if (!isLookedAround && work != null) {
            view.fit(buildings(), px(EDGE));
        }
    }

    Point middleOf(int building) {
        Point2D middle = view.screen(buildings().get(building).place());
        return new Point((int) Math.round(middle.getX()), (int) Math.round(middle.getY()));
    }

    private double diameter() {
        return Math.clamp(view.step() * SHARE_OF_THE_GAP, px(SMALLEST), px(LARGEST));
    }

    private int at(Point point) {
        return IntStream.range(0, buildings().size())
                .filter(i -> view.screen(buildings().get(i).place()).distance(point) <= diameter() / 2)
                .findFirst().orElse(-1);
    }

    // a new building is held above the surface; without a point it is somewhere else
    void hold(PlanetBuilding kind, PlanetType type, Point point) {
        ghost = point == null || !contains(point) ? null : new Ghost(kind, edit.typeId(kind, type), null,
                edit.landing(work.template(), null, view.place(point)));
        repaint();
    }

    void letGo(PlanetBuilding kind, Point point) {
        ghost = null;
        repaint();
        if (contains(point)) {
            listener.placed(kind, view.place(point));
        }
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        int building = at(event.getPoint());
        Link link = linkAt(event.getPoint());
        return ghost != null ? null : building >= 0 ? PlanetTemplateDrawing.describe(work, chains, building)
                : link == null ? null : PlanetTemplateText.describe(link, links, chains);
    }

    private Link linkAt(Point point) {
        return at(point) >= 0 ? null : PlanetTemplatePainter.linkAt(work.template(),
                building -> view.screen(buildings().get(building).place()), point);
    }

    private final class Mouse extends MouseAdapter {

        private Point pressed;
        private int held = -1;
        private boolean isPanning;
        private boolean isDragging;
        private Set<Integer> before = Set.of();

        @Override
        public void mousePressed(MouseEvent e) {
            requestFocusInWindow();
            if (pressed != null) {
                return;
            }
            pressed = e.getPoint();
            isDragging = false;
            isPanning = !SwingUtilities.isLeftMouseButton(e);
            held = isPanning ? -1 : at(e.getPoint());
            if (isPanning) {
                return;
            }
            boolean isAdding = isAdding(e);
            before = isAdding ? chosen() : Set.of();
            if (held >= 0) {
                Set<Integer> next = new TreeSet<>(chosen);
                if (isAdding && !next.add(held)) {
                    next.remove(held);
                } else if (!isAdding && !chosen.contains(held)) {
                    next = Set.of(held);
                }
                choose(next);
            } else if (e.getClickCount() == 2) {
                showAll();
            } else if (!isAdding) {
                choose(Set.of());
            }
        }

        private static boolean isAdding(MouseEvent e) {
            return e.isControlDown() || e.isMetaDown() || e.isShiftDown();
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (pressed == null || !isDragging && pressed.distance(e.getPoint()) < px(FAR_ENOUGH)) {
                return;
            }
            isDragging = true;
            if (isPanning) {
                setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                isLookedAround = true;
                view.pan(e.getX() - pressed.x, e.getY() - pressed.y);
                pressed = e.getPoint();
            } else if (held >= 0) {
                Building building = buildings().get(held);
                ghost = new Ghost(work.kind(held), PlanetTemplatePainter.picture(building), held,
                        edit.landing(work.template(), held, wanted(e)));
            } else {
                frame = new Rectangle(pressed);
                frame.add(e.getPoint());
                Set<Integer> inside = new TreeSet<>(before);
                IntStream.range(0, buildings().size()).filter(i -> frame.contains(middleOf(i))).forEach(inside::add);
                choose(inside);
            }
            repaint();
        }

        // the building keeps its place under the pointer
        private Place wanted(MouseEvent e) {
            Point2D middle = view.screen(buildings().get(held).place());
            return view.place(new Point2D.Double(middle.getX() + e.getX() - pressed.x,
                    middle.getY() + e.getY() - pressed.y));
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            if (pressed == null || isPanning == SwingUtilities.isLeftMouseButton(e)) {
                return;
            }
            int moved = isDragging && ghost != null ? held : -1;
            Place wanted = moved < 0 ? null : wanted(e);
            boolean isClicked = !isDragging && held >= 0 && !isAdding(e);
            pressed = null;
            ghost = null;
            frame = null;
            setCursor(null);
            repaint();
            if (moved >= 0) {
                listener.moved(moved, wanted);
            } else if (isClicked) {
                choose(Set.of(held));
            }
        }

        @Override
        public void mouseMoved(MouseEvent e) {
            point(at(e.getPoint()), linkAt(e.getPoint()));
        }

        @Override
        public void mouseExited(MouseEvent e) {
            point(-1, null);
        }

        @Override
        public void mouseWheelMoved(MouseWheelEvent e) {
            isLookedAround = true;
            view.zoom(e.getPoint(), Math.pow(WHEEL_ZOOM, -e.getPreciseWheelRotation()));
            repaint();
        }

        private void point(int building, Link link) {
            if (pointed != building || !Objects.equals(pointedLink, link)) {
                pointed = building;
                pointedLink = link;
                repaint();
            }
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (work == null) {
            return;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        g.setFont(getFont().deriveFont(Font.BOLD, getFont().getSize2D() - px(2f)));
        PlanetTemplate template = work.template();
        int moved = ghost == null || ghost.moved() == null ? -1 : ghost.moved();
        Set<Integer> lit = pointed >= 0 ? Set.of(pointed) : chosen;
        for (Link link : template.links()) {
            if (link.from() != moved && link.to() != moved) {
                painter.link(g, view.screen(template.buildings().get(link.from()).place()),
                        view.screen(template.buildings().get(link.to()).place()),
                        link.equals(pointedLink) || PlanetTemplatePainter.isUsedBy(template, link, lit));
            }
        }
        for (int i = 0; i < template.buildings().size(); i++) {
            if (i != moved) {
                paint(g, i);
            }
        }
        if (ghost != null) {
            g.setComposite(AlphaComposite.SrcOver.derive(GHOST));
            painter.building(g, ghost.kind(), ghost.picture(), view.screen(ghost.place()), diameter(), true);
            g.setComposite(AlphaComposite.SrcOver);
        }
        if (frame != null) {
            g.setColor(UiColors.withAlpha(painter.colors().accent(), 40));
            g.fill(frame);
            g.setColor(painter.colors().accent());
            g.setStroke(Shapes.thinLine());
            g.draw(frame);
        }
        g.dispose();
    }

    private void paint(Graphics2D g, int building) {
        Point2D middle = view.screen(buildings().get(building).place());
        double size = diameter();
        if (chosen.contains(building)) {
            painter.halo(g, middle, size);
        }
        painter.building(g, work, building, middle, size, building == pointed);
        String badge = badge(building);
        double side = size * 0.36;
        if (!badge.isEmpty()) {
            badge(g, badge, middle.getX() + side, middle.getY() + side, painter.colors().foreground());
        }
        if (notWorking.contains(building)) {
            badge(g, "!", middle.getX() + side, middle.getY() - side, UiColors.warning());
        }
    }

    private String badge(int building) {
        int heads = buildings().get(building).heads();
        return heads > 0 ? String.valueOf(heads) : PlanetTemplateText.numberOf(work, building);
    }

    private void badge(Graphics2D g, String text, double x, double y, Color color) {
        FontMetrics metrics = g.getFontMetrics();
        double height = metrics.getAscent() + px(1.0);
        double width = Math.max(height, metrics.stringWidth(text) + 2.0 * px(BADGE_PADDING));
        RoundRectangle2D pill = new RoundRectangle2D.Double(x - width / 2, y - height / 2, width, height, height,
                height);
        g.setColor(painter.colors().card());
        g.fill(pill);
        g.setColor(color);
        g.setStroke(Shapes.thinLine());
        g.draw(pill);
        g.drawString(text, (float) (x - metrics.stringWidth(text) / 2.0),
                (float) (y + (metrics.getAscent() - metrics.getDescent()) / 2.0));
    }
}
