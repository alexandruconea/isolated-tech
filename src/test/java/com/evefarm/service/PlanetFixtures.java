package com.evefarm.service;

import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetColony;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetPin;
import com.evefarm.model.PlanetRoute;
import com.evefarm.model.PlanetSchematic;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class PlanetFixtures {

    public static final int COMMAND_CENTER = 2524;
    public static final int STORAGE_FACILITY = 2541;
    public static final int LAUNCHPAD = 2544;
    public static final int EXTRACTOR = 2848;
    public static final int FACTORY = 2473;

    public static final int BASE_METALS = 2267;
    public static final int AQUEOUS_LIQUIDS = 2268;
    public static final int ELECTROLYTES = 2390;
    public static final int REACTIVE_METALS = 2398;
    public static final int WATER = 3645;
    public static final int COOLANT = 9832;

    public static final int WATER_SCHEMATIC = 121;
    public static final int REACTIVE_METALS_SCHEMATIC = 126;
    public static final int COOLANT_SCHEMATIC = 66;

    public static PlanetCatalog catalog() {
        Map<Integer, PlanetSchematic> schematics = Stream.of(
                        new PlanetSchematic(WATER_SCHEMATIC, "Water", 1800, WATER, 20,
                                Map.of(AQUEOUS_LIQUIDS, 3000)),
                        new PlanetSchematic(REACTIVE_METALS_SCHEMATIC, "Reactive Metals", 1800, REACTIVE_METALS, 20,
                                Map.of(BASE_METALS, 3000)),
                        new PlanetSchematic(COOLANT_SCHEMATIC, "Coolant", 3600, COOLANT, 5,
                                Map.of(ELECTROLYTES, 40, WATER, 40)))
                .collect(Collectors.toMap(PlanetSchematic::schematicId, schematic -> schematic));
        Map<Integer, PlanetItem> items = Stream.of(
                        new PlanetItem(COMMAND_CENTER, "Barren Command Center", 1027, 1000, 500),
                        new PlanetItem(STORAGE_FACILITY, "Barren Storage Facility", 1029, 0, 12000),
                        new PlanetItem(LAUNCHPAD, "Barren Launchpad", 1030, 0, 10000),
                        new PlanetItem(EXTRACTOR, "Barren Extractor Control Unit", 1063, 0, 0),
                        new PlanetItem(FACTORY, "Barren Basic Industry Facility", 1028, 0, 0),
                        new PlanetItem(BASE_METALS, "Base Metals", 1032, 0.005, 0),
                        new PlanetItem(AQUEOUS_LIQUIDS, "Aqueous Liquids", 1032, 0.005, 0),
                        new PlanetItem(ELECTROLYTES, "Electrolytes", 1042, 0.19, 0),
                        new PlanetItem(REACTIVE_METALS, "Reactive Metals", 1042, 0.19, 0),
                        new PlanetItem(WATER, "Water", 1042, 0.19, 0),
                        new PlanetItem(COOLANT, "Coolant", 1034, 0.75, 0))
                .collect(Collectors.toMap(PlanetItem::typeId, item -> item));
        return new PlanetCatalog(schematics, items);
    }

    public static PlanetCatalog everyRecipe() {
        return PlanetCatalogService.parse(read("planetSchematics.csv"), read("planetSchematicsTypeMap.csv"),
                read("invTypes.csv"));
    }

    private static String read(String file) {
        try (InputStream in = PlanetFixtures.class.getResourceAsStream("/planets/" + file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static int typeId(PlanetCatalog catalog, String name) {
        return catalog.items().values().stream().filter(item -> item.name().equals(name)).findFirst().orElseThrow()
                .typeId();
    }

    static PlanetColony colony(Instant lastUpdate, List<PlanetPin> pins, List<PlanetRoute> routes) {
        return new PlanetColony(42L, "Pilot", 101L, "Uedama IV", "barren", 30_002_537L, "Uedama", 0.5, 4, lastUpdate,
                pins, routes);
    }

    static PlanetPin building(long pinId, int typeId, Map<Integer, Long> contents) {
        return new PlanetPin(pinId, typeId, contents, null, null, null, null, null);
    }

    static PlanetPin extractor(long pinId, int product, int perCycle, int cycleSeconds, Instant installed,
                               Instant expires) {
        return new PlanetPin(pinId, EXTRACTOR, Map.of(), installed, expires, null, null,
                new PlanetPin.Program(cycleSeconds, product, perCycle, 5));
    }

    static PlanetPin factory(long pinId, int schematicId) {
        return factory(pinId, schematicId, null);
    }

    static PlanetPin factory(long pinId, int schematicId, Instant lastCycleStart) {
        return new PlanetPin(pinId, FACTORY, Map.of(), null, null, lastCycleStart, schematicId, null);
    }

    static PlanetRoute route(long routeId, long from, long to, int typeId, long quantity) {
        return new PlanetRoute(routeId, from, to, typeId, quantity);
    }

    // an extractor, and a Water factory with enough in the launchpad to work for some four days
    public static String extractorLayout(Instant installed, Instant expires) {
        return """
                {"pins": [
                  {"pin_id": 1, "type_id": 2544, "contents": [{"type_id": 3645, "amount": 120},
                   {"type_id": 2268, "amount": 600000}]},
                  {"pin_id": 2, "type_id": 2848, "install_time": "%s", "expiry_time": "%s",
                   "extractor_details": {"cycle_time": 3600, "product_type_id": 2268, "qty_per_cycle": 1000,
                    "heads": [{"head_id": 0, "latitude": 1.0, "longitude": 2.0},
                     {"head_id": 1, "latitude": 1.1, "longitude": 2.1}], "head_radius": 0.02}},
                  {"pin_id": 3, "type_id": 2473, "factory_details": {"schematic_id": 121}}
                ], "routes": [
                  {"route_id": 7, "source_pin_id": 2, "destination_pin_id": 1, "content_type_id": 2268,
                   "quantity": 90000.0},
                  {"route_id": 8, "source_pin_id": 1, "destination_pin_id": 3, "content_type_id": 2268,
                   "quantity": 3000.0},
                  {"route_id": 9, "source_pin_id": 3, "destination_pin_id": 1, "content_type_id": 3645,
                   "quantity": 20.0}
                ], "links": []}
                """.formatted(installed, expires);
    }

    private PlanetFixtures() {
    }
}
