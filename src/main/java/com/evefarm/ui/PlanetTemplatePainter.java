package com.evefarm.ui;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.PlanetTemplateWork;
import com.evefarm.ui.base.UiColors;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.Comparator;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.ToDoubleFunction;

import static com.evefarm.ui.scale.Scale.px;

// how the buildings and the links of a template look, wherever they are drawn
final class PlanetTemplatePainter {

    private static final int PICTURE = 20;
    private static final int LINK_ALPHA = 70;
    private static final double HALO = 4.5;
    private static final double NEAR_A_LINK = 6;

    private final JComponent on;
    private final ItemIconService icons;
    private StarMapColors colors = StarMapColors.ofTheme();

    PlanetTemplatePainter(JComponent on, ItemIconService icons) {
        this.on = on;
        this.icons = icons;
    }

    void readTheme() {
        colors = StarMapColors.ofTheme();
    }

    StarMapColors colors() {
        return colors;
    }

    static boolean isUsedBy(PlanetTemplate template, Link link, Set<Integer> buildings) {
        return template.routes().stream()
                .filter(route -> buildings.contains(route.from()) || buildings.contains(route.to()))
                .anyMatch(link::isOn);
    }

    static Link linkAt(PlanetTemplate template, IntFunction<Point2D> middle, Point2D point) {
        ToDoubleFunction<Link> distance = link -> new Line2D.Double(middle.apply(link.from()),
                middle.apply(link.to())).ptSegDist(point);
        return template.links().stream().filter(link -> distance.applyAsDouble(link) <= px(NEAR_A_LINK))
                .min(Comparator.comparingDouble(distance)).orElse(null);
    }

    void link(Graphics2D g, Point2D from, Point2D to, boolean lit) {
        g.setColor(lit ? colors.accent() : UiColors.withAlpha(colors.foreground(), LINK_ALPHA));
        g.setStroke(new BasicStroke(px(lit ? 3f : 1.5f)));
        g.draw(new Line2D.Double(from, to));
    }

    void building(Graphics2D g, PlanetTemplateWork work, int index, Point2D middle, double size, boolean marked) {
        Building building = work.template().buildings().get(index);
        building(g, work.kind(index), picture(building), middle, size, marked);
    }

    static int picture(Building building) {
        return building.productId() == null ? building.typeId() : building.productId();
    }

    void halo(Graphics2D g, Point2D middle, double size) {
        double wide = size + 2 * px(HALO);
        g.setColor(UiColors.blend(colors.accent(), colors.card(), 0.45));
        g.fill(new Ellipse2D.Double(middle.getX() - wide / 2, middle.getY() - wide / 2, wide, wide));
        g.setColor(colors.accent());
        g.setStroke(new BasicStroke(px(1.5f)));
        g.draw(new Ellipse2D.Double(middle.getX() - wide / 2, middle.getY() - wide / 2, wide, wide));
    }

    void building(Graphics2D g, PlanetBuilding kind, int picture, Point2D middle, double size, boolean marked) {
        Color hue = hue(kind);
        Ellipse2D circle = new Ellipse2D.Double(middle.getX() - size / 2, middle.getY() - size / 2, size, size);
        g.setColor(UiColors.blend(hue, colors.card(), 0.25));
        g.fill(circle);
        g.setColor(marked ? colors.foreground() : hue);
        g.setStroke(new BasicStroke(px(marked ? 2.5f : 1.8f)));
        g.draw(circle);
        icons.liveImage(EveImage.item(picture), PICTURE).paintIcon(on, g,
                (int) Math.round(middle.getX() - px(PICTURE) / 2.0),
                (int) Math.round(middle.getY() - px(PICTURE) / 2.0));
    }

    Color hue(PlanetBuilding kind) {
        return switch (kind) {
            case null -> colors.muted();
            case EXTRACTOR, EXTRACTOR_HEAD -> colors.hue(StarMapColors.ORANGE);
            case BASIC_FACTORY, ADVANCED_FACTORY, HIGH_TECH_FACTORY -> colors.hue(StarMapColors.BLUE);
            case STORAGE, LAUNCHPAD -> colors.hue(StarMapColors.GREEN);
        };
    }
}
