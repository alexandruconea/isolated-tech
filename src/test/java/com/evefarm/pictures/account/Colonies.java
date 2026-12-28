package com.evefarm.pictures.account;

import com.evefarm.util.Json;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

final class Colonies {

    private static final String COLONIES = """
            SABLE  | Osmon   | VII | Barren    | 5 | Base Metals       | Noble Metals    | Mechanical Parts      \
            | 2900 | 4 | 1.6  | 0.8 | 10400
            SABLE  | Osmon   | III | Storm     | 5 | Ionic Solutions   | Aqueous Liquids | Coolant               \
            | 1500 | 4 | 3.72 | 0.8 | 15800
            SABLE  | Korsiki | VI  | Gas       | 5 | Reactive Gas      | Noble Gas       | Oxides                \
            | 1200 | 4 | 1.6  | 0.8 | 11200
            SABLE  | Isanamo | VII | Lava      | 5 | Base Metals       | Heavy Metals    | Construction Blocks   \
            | 5400 | 4 | 4.3  | 1.1 | 12600
            SABLE  | Isanamo | I   | Lava      | 5 | Non-CS Crystals   | Felsic Magma    | Miniature Electronics \
            | 800  | 7 | 2.2  | 0.9 | 13600
            DMITRI | Isanamo | VI  | Temperate | 4 | Complex Organisms | Microorganisms  | Fertilizer            \
            | 1900 | 7 | 5.9  | 1.3 | 21400
            DMITRI | Osmon   | I   | Barren    | 4 | Microorganisms    | Aqueous Liquids | Test Cultures         \
            | 1100 | 7 | 2.8  | 0.7 | 14700
            """;
    private static final long FIRST_PLANET = 40_009_101;
    private static final int PAD = 1;
    private static final int FIRST_EXTRACTOR = 2;
    private static final int FIRST_BASIC_FACTORY = 10;
    private static final int FIRST_ADVANCED_FACTORY = 20;

    private record Refined(int raw, long schematic, int product) {
    }

    private final Book book;
    private final Row colony;
    private final List<Map<String, Object>> pins = new ArrayList<>();
    private final List<Map<String, Object>> routes = new ArrayList<>();

    private Colonies(Book book, Row colony) {
        this.book = book;
        this.colony = colony;
    }

    static void write(Book book) {
        List<Row> colonies = Row.of(COLONIES);
        for (int i = 0; i < colonies.size(); i++) {
            new Colonies(book, colonies.get(i)).write(FIRST_PLANET + i);
        }
    }

    private void write(long planet) {
        Refined first = refined(colony.text(5));
        Refined second = refined(colony.text(6));
        int product = book.type(colony.text(7));
        long schematic = book.number("SELECT schematic_id FROM sde_planet_schematic WHERE output_type_id = ?", product)
                .longValue();
        pins.add(pin(PAD, "Launchpad", Map.of("contents", List.of(
                amount(first.raw(), 41_000, 60_000), amount(second.raw(), 38_000, 60_000),
                amount(first.product(), 420, 900), amount(second.product(), 380, 900),
                Map.of("type_id", product, "amount", colony.whole(8))))));
        extract(FIRST_EXTRACTOR, first.raw(), colony.whole(12));
        extract(FIRST_EXTRACTOR + 1, second.raw(), colony.whole(12) + 700);
        for (int i = 0; i < 4; i++) {
            Refined made = i < 2 ? first : second;
            produce(FIRST_BASIC_FACTORY + i, "Basic Industry Facility", made.schematic(), made.product(), 20);
            route(PAD, FIRST_BASIC_FACTORY + i, made.raw(), 3_000);
        }
        for (int i = 0; i < 2; i++) {
            produce(FIRST_ADVANCED_FACTORY + i, "Advanced Industry Facility", schematic, product, 5);
            route(PAD, FIRST_ADVANCED_FACTORY + i, first.product(), 40);
            route(PAD, FIRST_ADVANCED_FACTORY + i, second.product(), 40);
        }
        String system = colony.text(1);
        book.add("""
                planet_colony (character_id, planet_id, solar_system_id, planet_type, planet_name, upgrade_level,
                last_update, layout_json, updated_at)""",
                colony.pilot(0), planet, book.system(system), colony.text(3).toLowerCase(),
                system + " " + colony.text(2), colony.whole(4), book.ago(colony.number(11)),
                Json.write(Map.of("pins", pins, "routes", routes, "links", List.of())), book.now());
    }

    private Refined refined(String raw) {
        return book.read("""
                SELECT type_id, schematic_id, output_type_id FROM sde_planet_schematic JOIN sde_planet_schematic_input
                USING (schematic_id) WHERE type_id = ?""",
                row -> new Refined(row.getInt(1), row.getLong(2), row.getInt(3)), book.type(raw)).getFirst();
    }

    private Map<String, Object> pin(int id, String building, Map<String, Object> more) {
        Map<String, Object> pin = new LinkedHashMap<>();
        pin.put("pin_id", id);
        pin.put("type_id", book.type(colony.text(3) + " " + building));
        pin.putAll(more);
        return pin;
    }

    private Map<String, Object> amount(int type, int least, int more) {
        return Map.of("type_id", type, "amount", least + book.chance().nextInt(more));
    }

    private void extract(int id, int raw, int perCycle) {
        Instant started = book.ago(colony.number(10));
        List<Map<String, Object>> heads = IntStream.range(0, 5).mapToObj(head -> Map.<String, Object>of(
                "head_id", head, "latitude", 1 + head / 10.0, "longitude", 2 + head / 10.0)).toList();
        pins.add(pin(id, "Extractor Control Unit", Map.of("install_time", started.toString(),
                "expiry_time", started.plus(Duration.ofDays(colony.whole(9))).toString(),
                "extractor_details", Map.of("cycle_time", 3_600, "product_type_id", raw, "qty_per_cycle", perCycle,
                        "heads", heads, "head_radius", 0.02))));
        route(id, PAD, raw, 100_000);
    }

    private void produce(int id, String building, long schematic, int product, int perCycle) {
        pins.add(pin(id, building, Map.of("last_cycle_start", book.ago(colony.number(11) + 0.01).toString(),
                "factory_details", Map.of("schematic_id", schematic), "schematic_id", schematic)));
        route(id, PAD, product, perCycle);
    }

    private void route(int from, int to, int type, int quantity) {
        routes.add(Map.of("route_id", routes.size() + 1, "source_pin_id", from, "destination_pin_id", to,
                "content_type_id", type, "quantity", quantity));
    }
}
