package com.evefarm.pictures.account;

import java.util.List;

final class Workbench {

    private static final String JOBS = """
            DMITRI | build    | active    | Jaguar                    | 10  | 2.1  | 1.3
            DMITRI | build    | active    | Wolf                      | 10  | 1.9  | 1.6
            DMITRI | build    | ready     | Damage Control II         | 100 | 3.0  | -0.1
            DMITRI | build    | active    | Hobgoblin II              | 400 | 1.2  | 0.7
            DMITRI | invent   | active    | Jaguar                    | 8   | 0.4  | 0.3
            DMITRI | copy     | active    | Rifter                    | 20  | 1.1  | 2.4
            DMITRI | material | active    | Hammerhead II             | 1   | 6.0  | 9.2
            DMITRI | time     | active    | Rifter                    | 1   | 12.0 | 4.5
            DMITRI | react    | active    | Crystalline Carbonide     | 40  | 1.7  | 0.8
            DMITRI | react    | ready     | Titanium Carbide          | 40  | 3.2  | -0.3
            KESSA  | build    | active    | Nanite Repair Paste       | 60  | 0.9  | 1.8
            KESSA  | build    | delivered | Drone Damage Amplifier II | 60  | 8.0  | -5.6
            DMITRI | build    | delivered | Jaguar                    | 10  | 9.0  | -5.8
            DMITRI | build    | delivered | Hobgoblin II              | 400 | 7.5  | -5.7
            DMITRI | invent   | delivered | Wolf                      | 8   | 6.0  | -5.1
            SABLE  | build    | delivered | Nitrogen Fuel Block       | 100 | 5.0  | -4.3
            """;
    private static final String BLUEPRINTS = """
            DMITRI | Jaguar                      | 3  | 6  | 9
            DMITRI | Jaguar                      | 3  | 6  | 6
            DMITRI | Wolf                        | 3  | 6  | 7
            DMITRI | Wolf                        | 3  | 6  | 4
            DMITRI | Damage Control II           | 2  | 4  | 20
            DMITRI | Damage Control II           | 2  | 4  | 17
            DMITRI | Hobgoblin II                | 2  | 4  | 31
            DMITRI | Hobgoblin II                | 2  | 4  | 28
            DMITRI | Hammerhead II               | 2  | 4  | 18
            DMITRI | Hammerhead II               | 2  | 4  | 15
            KESSA  | Drone Damage Amplifier II   | 2  | 4  | 24
            KESSA  | Drone Damage Amplifier II   | 2  | 4  | 21
            DMITRI | Large Shield Extender II    | 2  | 4  | 14
            DMITRI | Large Shield Extender II    | 2  | 4  | 11
            DMITRI | Ballistic Control System II | 2  | 4  | 22
            DMITRI | Ballistic Control System II | 2  | 4  | 19
            DMITRI | Warp Scrambler II           | 2  | 4  | 16
            DMITRI | Warp Scrambler II           | 2  | 4  | 13
            DMITRI | Gila                        | 0  | 0  | 1
            KESSA  | Nanite Repair Paste         | 10 | 20 |
            DMITRI | Rifter                      | 10 | 20 |
            DMITRI | Drake                       | 10 | 20 |
            DMITRI | Raven                       | 10 | 18 |
            DMITRI | Caracal                     | 10 | 20 |
            DMITRI | Cap Booster 800             | 10 | 20 |
            DMITRI | Nitrogen Fuel Block         | 10 | 20 |
            DMITRI | Oxygen Fuel Block           | 10 | 20 |
            DMITRI | Scourge Cruise Missile      | 10 | 20 |
            DMITRI | Hammerhead I                | 10 | 20 |
            DMITRI | Hobgoblin I                 | 10 | 20 |
            DMITRI | Medium Micro Jump Drive     | 10 | 20 |
            DMITRI | Procurer                    | 10 | 20 |
            DMITRI | Retriever                   | 9  | 18 |
            DMITRI | Venture                     | 10 | 20 |
            DMITRI | Vexor                       | 10 | 20 |
            DMITRI | Moa                         | 10 | 20 |
            DMITRI | Algos                       | 10 | 20 |
            DMITRI | Salvager I                  | 10 | 20 |
            DMITRI | Orca                        | 10 | 20 |
            """;
    static final int BUILDING = 1;
    static final int ORIGINAL = -1;
    static final int COPY = -2;
    private static final long FIRST_JOB = 598_100_000L;
    private static final long FIRST_BLUEPRINT = 1_044_000_000_000L;

    static void write(Book book) {
        List<Row> jobs = Row.of(JOBS);
        for (int i = 0; i < jobs.size(); i++) {
            Row job = jobs.get(i);
            int activity = switch (job.text(1)) {
                case "build" -> BUILDING;
                case "time" -> 3;
                case "material" -> 4;
                case "copy" -> 5;
                case "invent" -> 8;
                default -> 9;
            };
            String product = job.text(3);
            long blueprint = book.blueprintOf(product);
            int runs = job.whole(4);
            book.add("""
                    industry_job (character_id, job_id, activity_id, status, blueprint_type_id, product_type_id, runs,
                    cost, facility_id, output_location_id, start_date, end_date)""",
                    job.pilot(0), FIRST_JOB + i, activity, job.text(2), blueprint,
                    activity == BUILDING || activity == 9 ? book.type(product) : blueprint, runs,
                    Book.cents(book.price(product) * runs * 0.022 + 9_000), Place.YARD, Place.YARD,
                    book.ago(job.number(5)), book.ago(-job.number(6)));
        }
        List<Row> blueprints = Row.of(BLUEPRINTS);
        for (int i = 0; i < blueprints.size(); i++) {
            Row owned = blueprints.get(i);
            boolean original = owned.textOrNull(4) == null;
            book.add("""
                    character_blueprint (character_id, item_id, type_id, location_id, location_flag, quantity,
                    material_efficiency, time_efficiency, runs)""",
                    owned.pilot(0), FIRST_BLUEPRINT + i, book.blueprintOf(owned.text(1)), Place.YARD, "Hangar",
                    original ? ORIGINAL : COPY, owned.whole(2), owned.whole(3), original ? ORIGINAL : owned.whole(4));
        }
    }

    private Workbench() {
    }
}
