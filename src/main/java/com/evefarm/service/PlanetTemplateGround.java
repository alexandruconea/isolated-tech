package com.evefarm.service;

import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Place;

import java.util.Comparator;
import java.util.List;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;

// where a building may stand, near the place it is wanted
final class PlanetTemplateGround {

    static final Place MIDDLE = new Place(rounded(Math.PI / 2), rounded(Math.PI / 2));
    // EVE keeps the middles of two buildings 0.012 apart
    static final double LEAST = 0.01201;
    private static final double AS_CLOSE = 0.0135;
    private static final double PULL = PlanetTemplateLayout.GAP * 0.7;
    private static final int SIDES = 6;
    private static final double PLACES = 1e5;

    static double rounded(double angle) {
        return Math.round(angle * PLACES) / PLACES;
    }

    private static Place rounded(Place place) {
        double longitude = place.longitude() % (2 * Math.PI);
        return new Place(rounded(place.latitude()), rounded(longitude < 0 ? longitude + 2 * Math.PI : longitude));
    }

    static Place nearest(List<Building> others, Place wanted) {
        Place beside = others.stream().flatMap(other -> around(other, others)).filter(place -> isFree(place, others))
                .min(Comparator.comparingDouble(wanted::angle)).orElse(null);
        return beside == null || isFree(wanted, others) && beside.angle(wanted) > PULL ? rounded(wanted) : beside;
    }

    private static boolean isFree(Place place, List<Building> others) {
        return others.stream().allMatch(other -> other.place().angle(place) >= LEAST);
    }

    // in line with its nearest neighbour, so that a colony keeps its pattern
    private static Stream<Place> around(Building building, List<Building> others) {
        Place middle = building.place();
        Place next = others.stream().filter(other -> other != building).map(Building::place)
                .min(Comparator.comparingDouble(middle::angle)).orElse(null);
        double first = next == null ? Math.PI / 2 : direction(middle, next);
        double gap = next == null ? PlanetTemplateLayout.GAP : middle.angle(next);
        return DoubleStream.of(PlanetTemplateLayout.GAP, gap >= LEAST && gap <= AS_CLOSE ? gap
                : PlanetTemplateLayout.GAP).distinct().boxed().flatMap(far -> IntStream.range(0, SIDES)
                .mapToObj(side -> at(middle, first + side * 2 * Math.PI / SIDES, far)));
    }

    // counted from the way to the pole
    private static double direction(Place from, Place to) {
        double across = to.longitude() - from.longitude();
        return Math.atan2(Math.sin(across) * Math.sin(to.latitude()),
                Math.sin(from.latitude()) * Math.cos(to.latitude())
                        - Math.cos(from.latitude()) * Math.sin(to.latitude()) * Math.cos(across));
    }

    private static Place at(Place from, double direction, double far) {
        double cosine = Math.cos(from.latitude()) * Math.cos(far)
                + Math.sin(from.latitude()) * Math.sin(far) * Math.cos(direction);
        double latitude = Math.acos(Math.clamp(cosine, -1, 1));
        double longitude = from.longitude() + Math.atan2(Math.sin(direction) * Math.sin(far)
                * Math.sin(from.latitude()), Math.cos(far) - Math.cos(from.latitude()) * cosine);
        return rounded(new Place(latitude, longitude));
    }

    private PlanetTemplateGround() {
    }
}
