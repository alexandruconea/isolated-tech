package com.evefarm.ui;

import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Place;

import java.awt.geom.Point2D;
import java.util.List;
import java.util.function.ToDoubleFunction;

import static com.evefarm.ui.scale.Scale.px;

// the part of the planet that is seen while a template is edited, north up
final class PlanetTemplateView {

    // how far apart two neighbours stand, on the planet and on the screen
    private static final double GAP = 0.0123;
    private static final double USUAL_STEP = 58;
    private static final double LEAST_STEP = 22;
    private static final double MOST_STEP = 130;
    private static final double NEAREST_TO_THE_POLE = 0.05;

    private double latitude = Math.PI / 2;
    private double longitude = Math.PI / 2;
    private double narrower = 1;
    private double scale = px(USUAL_STEP) / GAP;
    private double width;
    private double height;

    void resize(double newWidth, double newHeight) {
        width = newWidth;
        height = newHeight;
    }

    double step() {
        return scale * GAP;
    }

    Point2D screen(Place place) {
        return new Point2D.Double(
                width / 2 + Math.IEEEremainder(place.longitude() - longitude, 2 * Math.PI) * narrower * scale,
                height / 2 + (place.latitude() - latitude) * scale);
    }

    Place place(Point2D point) {
        return at((point.getX() - width / 2) / scale, (point.getY() - height / 2) / scale);
    }

    private Place at(double east, double south) {
        return new Place(Math.clamp(latitude + south, NEAREST_TO_THE_POLE, Math.PI - NEAREST_TO_THE_POLE),
                longitude + east / narrower);
    }

    void fit(List<Building> buildings, double edge) {
        if (buildings.isEmpty()) {
            return;
        }
        double first = buildings.getFirst().longitude();
        ToDoubleFunction<Building> east = building ->
                Math.IEEEremainder(building.longitude() - first, 2 * Math.PI);
        double left = buildings.stream().mapToDouble(east).min().orElse(0);
        double right = buildings.stream().mapToDouble(east).max().orElse(0);
        double top = buildings.stream().mapToDouble(Building::latitude).min().orElse(0);
        double bottom = buildings.stream().mapToDouble(Building::latitude).max().orElse(0);
        latitude = (top + bottom) / 2;
        longitude = first + (left + right) / 2;
        narrower = Math.sin(Math.clamp(latitude, NEAREST_TO_THE_POLE, Math.PI - NEAREST_TO_THE_POLE));
        scale = Math.min(px(USUAL_STEP) / GAP, Math.min(
                Math.max(1, width - 2 * edge) / Math.max((right - left) * narrower, 1e-9),
                Math.max(1, height - 2 * edge) / Math.max(bottom - top, 1e-9)));
    }

    void zoom(Point2D on, double factor) {
        Place kept = place(on);
        scale = Math.clamp(scale * factor, Math.min(scale, px(LEAST_STEP) / GAP),
                px(MOST_STEP) / GAP);
        Point2D moved = screen(kept);
        pan(on.getX() - moved.getX(), on.getY() - moved.getY());
    }

    void grow(double grown) {
        scale *= grown;
    }

    void pan(double dx, double dy) {
        Place middle = at(-dx / scale, -dy / scale);
        latitude = middle.latitude();
        longitude = middle.longitude();
    }

    boolean shows(Place place, double edge) {
        Point2D point = screen(place);
        return point.getX() >= edge && point.getX() <= width - edge && point.getY() >= edge
                && point.getY() <= height - edge;
    }
}
