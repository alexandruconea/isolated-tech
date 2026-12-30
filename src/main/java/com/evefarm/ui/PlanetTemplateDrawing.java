package com.evefarm.ui;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.model.PlanetTemplate.Route;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetTemplateLinks;
import com.evefarm.service.PlanetTemplateWork;
import com.evefarm.ui.scale.Sizes;
import com.evefarm.util.Text;
import com.formdev.flatlaf.ui.FlatUIUtils;

import javax.swing.JComponent;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.evefarm.ui.scale.Scale.px;

final class PlanetTemplateDrawing extends JComponent {

    private static final int HEIGHT = 230;
    static final int LEAST_WIDTH = 220;
    private static final double SIZE = 32;
    private static final double SMALLEST = 24;
    private static final double EDGE = 12;
    private static final double SHARE_OF_THE_GAP = 0.8;
    private static final double MOST_STEP = 52;

    private final transient PlanetTemplatePainter painter;
    private transient PlanetTemplateWork work;
    private transient PlanetChains chains;
    private transient List<Point2D> flat = List.of();
    private transient PlanetTemplateLinks links;
    private int pointed = -1;
    private transient Link pointedLink;

    PlanetTemplateDrawing(ItemIconService icons) {
        painter = new PlanetTemplatePainter(this, icons);
        Sizes.prefer(this, LEAST_WIDTH, HEIGHT);
        Sizes.least(this, LEAST_WIDTH, HEIGHT);
        setToolTipText("");
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                point(at(e), linkAt(e));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                point(-1, null);
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    void show(PlanetTemplateWork newWork, PlanetTemplateLinks newLinks, PlanetChains newChains) {
        work = newWork;
        links = newLinks;
        chains = newChains;
        flat = flat(work.template());
        painter.readTheme();
        pointed = -1;
        pointedLink = null;
        repaint();
    }

    // the surface around the middle of the colony laid flat, north up
    static List<Point2D> flat(PlanetTemplate template) {
        List<Building> buildings = template.buildings();
        double latitude = buildings.stream().mapToDouble(Building::latitude).average().orElse(0);
        double narrower = Math.abs(Math.sin(latitude));
        double first = buildings.getFirst().longitude();
        return buildings.stream().<Point2D>map(building -> new Point2D.Double(
                Math.IEEEremainder(building.longitude() - first, 2 * Math.PI) * narrower,
                building.latitude())).toList();
    }

    private record Places(List<Point2D> middles, double size) {
    }

    private Places places() {
        double left = flat.stream().mapToDouble(Point2D::getX).min().orElse(0);
        double right = flat.stream().mapToDouble(Point2D::getX).max().orElse(0);
        double top = flat.stream().mapToDouble(Point2D::getY).min().orElse(0);
        double bottom = flat.stream().mapToDouble(Point2D::getY).max().orElse(0);
        double gap = work.template().links().stream().mapToDouble(work.template()::angle).min().orElse(1);
        double room = px(SIZE) + 2 * px(EDGE);
        double scale = Math.min(px(MOST_STEP) / Math.max(gap, 1e-9), Math.min(
                (getWidth() - room) / Math.max(right - left, 1e-9),
                (getHeight() - room) / Math.max(bottom - top, 1e-9)));
        double size = Math.clamp(gap * scale * SHARE_OF_THE_GAP, px(SMALLEST), px(SIZE));
        return new Places(flat.stream().<Point2D>map(place -> new Point2D.Double(
                getWidth() / 2.0 + (place.getX() - (left + right) / 2) * scale,
                getHeight() / 2.0 + (place.getY() - (top + bottom) / 2) * scale)).toList(), size);
    }

    private int at(MouseEvent event) {
        if (work == null) {
            return -1;
        }
        Places places = places();
        return IntStream.range(0, places.middles().size())
                .filter(i -> places.middles().get(i).distance(event.getPoint()) <= places.size() / 2)
                .findFirst().orElse(-1);
    }

    private Link linkAt(MouseEvent event) {
        return work == null || at(event) >= 0 ? null
                : PlanetTemplatePainter.linkAt(work.template(), places().middles()::get, event.getPoint());
    }

    private void point(int building, Link link) {
        if (pointed != building || !Objects.equals(pointedLink, link)) {
            pointed = building;
            pointedLink = link;
            repaint();
        }
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        int building = at(event);
        Link link = linkAt(event);
        return building >= 0 ? describe(work, chains, building)
                : link == null ? null : PlanetTemplateText.describe(link, links, chains);
    }

    static String describe(PlanetTemplateWork work, PlanetChains chains, int index) {
        Building building = work.template().buildings().get(index);
        List<String> lines = new ArrayList<>();
        String name = chains.name(building.typeId());
        lines.add(building.productId() == null ? name
                : name + (building.heads() > 0 ? ", " + PlanetBuilding.EXTRACTOR_HEAD.counted(building.heads()) : "")
                + ": " + chains.name(building.productId()));
        add(lines, "Gets ", work.template().routes().stream().filter(route -> route.to() == index).toList(), chains);
        add(lines, "Sends ", work.template().routes().stream().filter(route -> route.from() == index).toList(), chains);
        return String.join("\n", lines);
    }

    private static void add(List<String> lines, String verb, List<Route> routes, PlanetChains chains) {
        if (!routes.isEmpty()) {
            lines.add(verb + routes.stream().collect(Collectors.groupingBy(Route::typeId, Collectors.counting()))
                    .entrySet().stream().map(item -> chains.name(item.getKey())
                            + (item.getValue() == 1 ? "" : " (" + Text.count(item.getValue(), "route") + ")"))
                    .sorted().collect(Collectors.joining(", ")));
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (work == null) {
            return;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        FlatUIUtils.setRenderingHints(g);
        Places places = places();
        for (Link link : work.template().links()) {
            painter.link(g, places.middles().get(link.from()), places.middles().get(link.to()),
                    link.equals(pointedLink)
                            || PlanetTemplatePainter.isUsedBy(work.template(), link, Set.of(pointed)));
        }
        for (int i = 0; i < places.middles().size(); i++) {
            painter.building(g, work, i, places.middles().get(i), places.size(), i == pointed);
        }
        g.dispose();
    }
}
