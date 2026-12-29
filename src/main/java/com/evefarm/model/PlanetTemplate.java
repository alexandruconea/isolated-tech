package com.evefarm.model;

import java.util.List;
import java.util.stream.IntStream;

public record PlanetTemplate(String comment, int commandCenterLevel, List<Building> buildings, List<Link> links,
                             List<Route> routes) {

    public record Place(double latitude, double longitude) {

        // EVE measures the latitude from the pole
        public double angle(Place other) {
            double cosine = Math.cos(latitude) * Math.cos(other.latitude)
                    + Math.sin(latitude) * Math.sin(other.latitude) * Math.cos(longitude - other.longitude);
            return Math.acos(Math.clamp(cosine, -1, 1));
        }
    }

    public record Building(int typeId, double latitude, double longitude, int heads, Integer productId) {

        public Place place() {
            return new Place(latitude, longitude);
        }

        public Building at(Place place) {
            return new Building(typeId, place.latitude(), place.longitude(), heads, productId);
        }

        public Building making(Integer product) {
            return new Building(typeId, latitude, longitude, heads, product);
        }

        public Building with(int otherHeads) {
            return new Building(typeId, latitude, longitude, otherHeads, productId);
        }

        public Building ofType(int otherType) {
            return new Building(otherType, latitude, longitude, heads, productId);
        }
    }

    public record Link(int from, int to, int level) {

        public boolean joins(int one, int other) {
            return from == one && to == other || from == other && to == one;
        }

        public boolean isOn(Route route) {
            return IntStream.range(1, route.path().size())
                    .anyMatch(step -> joins(route.path().get(step - 1), route.path().get(step)));
        }
    }

    public record Route(List<Integer> path, int typeId, long quantity) {

        public int from() {
            return path.getFirst();
        }

        public int to() {
            return path.getLast();
        }
    }

    public int heads() {
        return buildings.stream().mapToInt(Building::heads).sum();
    }

    public double angle(Link link) {
        return buildings.get(link.from()).place().angle(buildings.get(link.to()).place());
    }
}
