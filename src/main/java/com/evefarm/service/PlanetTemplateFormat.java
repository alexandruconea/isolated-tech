package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.model.PlanetTemplate.Route;
import com.evefarm.util.Json;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class PlanetTemplateFormat {

    private static final int MOST_BUILDINGS = 500;
    private static final String LEVEL = "CmdCtrLv";
    private static final String COMMENT = "Cmt";
    private static final String BUILDINGS = "P";
    private static final String HEADS = "H";

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonPropertyOrder(alphabetic = true)
    private record File(@JsonProperty(LEVEL) Integer level, @JsonProperty(COMMENT) String comment,
                        @JsonProperty("Diam") Double diameter, @JsonProperty("Pln") Integer planetTypeId,
                        @JsonProperty(BUILDINGS) List<Pin> buildings, @JsonProperty("L") List<Join> links,
                        @JsonProperty("R") List<Way> routes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonPropertyOrder(alphabetic = true)
    private record Pin(@JsonProperty("T") Integer typeId, @JsonProperty("La") Double latitude,
                       @JsonProperty("Lo") Double longitude, @JsonProperty(HEADS) Integer heads,
                       @JsonProperty("S") Integer productId) {

        private boolean isWhole() {
            return typeId != null && latitude != null && longitude != null && Double.isFinite(latitude)
                    && Double.isFinite(longitude);
        }

        private Building building() {
            return new Building(typeId, latitude, longitude, heads == null ? 0 : Math.max(0, heads), productId);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonPropertyOrder(alphabetic = true)
    private record Join(@JsonProperty("S") int from, @JsonProperty("D") int to, @JsonProperty("Lv") int level) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonPropertyOrder(alphabetic = true)
    private record Way(@JsonProperty("P") List<Integer> path, @JsonProperty("T") int typeId,
                       @JsonProperty("Q") long quantity) {
    }

    static Optional<PlanetTemplate> read(String json) {
        try {
            return Optional.ofNullable(Json.read(json, File.class, "a template"))
                    .flatMap(PlanetTemplateFormat::template);
        } catch (IllegalStateException e) {
            return Optional.empty();
        }
    }

    private static Optional<PlanetTemplate> template(File file) {
        List<Pin> pins = orEmpty(file.buildings());
        List<Join> links = orEmpty(file.links());
        List<Way> routes = orEmpty(file.routes());
        int count = pins.size();
        boolean isWhole = count > 0 && count <= MOST_BUILDINGS
                && pins.stream().allMatch(pin -> pin != null && pin.isWhole())
                && links.stream().allMatch(link -> link != null && isIn(link.from(), count) && isIn(link.to(), count)
                && link.from() != link.to())
                && routes.stream().allMatch(route -> route != null && route.path() != null && route.path().size() > 1
                && route.path().stream().allMatch(stop -> stop != null && isIn(stop, count)));
        return !isWhole ? Optional.empty() : Optional.of(new PlanetTemplate(
                file.comment() == null ? "" : file.comment().strip(),
                CommandCenter.level(file.level() == null ? 0 : file.level()).level(),
                pins.stream().map(Pin::building).toList(),
                links.stream().map(link -> new Link(link.from() - 1, link.to() - 1, Math.max(0, link.level())))
                        .toList(),
                routes.stream().map(route -> new Route(route.path().stream().map(stop -> stop - 1).toList(),
                        route.typeId(), route.quantity())).toList()));
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    // the buildings of a file are counted from 1
    private static boolean isIn(int number, int count) {
        return number >= 1 && number <= count;
    }

    static String write(PlanetTemplate template, Planet planet) {
        return Json.write(new File(template.commandCenterLevel(), template.comment(), 2.0 * planet.radiusKm(),
                planet.type().typeId(), template.buildings().stream().map(building -> new Pin(building.typeId(),
                        building.latitude(), building.longitude(), building.heads(), building.productId())).toList(),
                template.links().stream().map(link -> new Join(link.from() + 1, link.to() + 1, link.level())).toList(),
                template.routes().stream().map(route -> new Way(route.path().stream().map(stop -> stop + 1).toList(),
                        route.typeId(), route.quantity())).toList()));
    }

    static String changed(String json, String comment, int level, int heads) {
        if (!(Json.tree(json, "a template") instanceof ObjectNode file)) {
            throw new IllegalArgumentException("Not a template");
        }
        file.put(LEVEL, level);
        file.put(COMMENT, comment);
        List<ObjectNode> extractors = new ArrayList<>();
        for (JsonNode building : file.path(BUILDINGS)) {
            if (building instanceof ObjectNode extractor && extractor.path(HEADS).asInt() > 0) {
                extractors.add(extractor);
            }
        }
        int tooMany = extractors.stream().mapToInt(extractor -> extractor.path(HEADS).asInt()).sum() - heads;
        while (tooMany-- > 0) {
            extractors.stream().max((one, other) -> Integer.compare(one.path(HEADS).asInt(), other.path(HEADS).asInt()))
                    .ifPresent(most -> most.put(HEADS, most.path(HEADS).asInt() - 1));
        }
        return Json.write(file);
    }

    private PlanetTemplateFormat() {
    }
}
