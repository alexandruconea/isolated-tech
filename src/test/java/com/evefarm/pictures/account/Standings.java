package com.evefarm.pictures.account;

import java.util.List;

final class Standings {

    private static final String FACTIONS = """
            500001 | 7.82  | 5.1  | 6.24 | 3.05  | 4.66
            500002 | -3.42 | -1.2 | -2.1 | -0.75 | -1.9
            500003 | 1.94  | 3.42 | 0.85 | 0.4   | 1.12
            500004 | -4.15 | 0.62 | -2.8 | -1.05 | -2.36
            500006 | 4.31  | 2.2  | 1.9  | 1.12  | 5.03
            500010 | -5.92 | -0.8 | -1.6 | -2.44 | -6.71
            500016 | 3.86  | 1.4  | 0.92 | 2.35  | 7.44
            """;
    private static final String CORPORATIONS = """
            1000002 | 4.92  | 1.6  | 6.4  |      |
            1000005 | 3.75  |      | 5.13 | 1.25 |
            1000035 | 9.61  | 4.12 | 5.5  | 2.2  | 3.9
            1000051 |       |      | 2.3  |      |
            1000086 |       | 6.1  |      |      |
            1000120 | -1.45 |      |      |      | -0.7
            1000125 | 5.4   | 2.9  | 1.8  | 0.9  | 6.12
            1000130 | 3.1   |      |      | 1.7  | 8.85
            1000182 | 2.7   |      |      |      | 1.3
            """;
    private static final String STANDINGS =
            "character_standings (character_id, from_id, from_type, standing, fetched_at)";

    static void write(Book book) {
        everyone(book, FACTIONS, "faction");
        everyone(book, CORPORATIONS, "npc_corp");
        agents(book, Pilot.NYX, 9.87, 0.6, """
                corporation_id = 1000035 AND level = 4 AND division_name IN ('Security', 'Distribution')
                ORDER BY solar_system_name <> 'Motsu', solar_system_name <> 'Saila', agent_id LIMIT 11""");
        agents(book, Pilot.NYX, 6.4, 0.75, """
                corporation_id IN (1000002, 1000005, 1000125) AND level IN (3, 4)
                AND region_name IN ('The Forge', 'The Citadel', 'Lonetrek') ORDER BY agent_id LIMIT 9""");
        agents(book, Pilot.TOVAN, 9.12, 0.8, """
                corporation_id = 1000130 AND level >= 3
                ORDER BY solar_system_name <> 'Osmon', solar_system_name <> 'Apanake', agent_id LIMIT 8""");
        agents(book, Pilot.DMITRI, 5.6, 0.7, """
                corporation_id IN (1000002, 1000005) AND level IN (3, 4) ORDER BY agent_id DESC LIMIT 6""");
    }

    private static void everyone(Book book, String table, String kind) {
        for (Row row : Row.of(table)) {
            for (Pilot pilot : Pilot.values()) {
                if (row.textOrNull(1 + pilot.ordinal()) != null) {
                    book.add(STANDINGS, pilot, row.whole(0), kind, row.number(1 + pilot.ordinal()), book.now());
                }
            }
        }
    }

    private static void agents(Book book, Pilot pilot, double best, double step, String which) {
        List<Long> agents = book.read("SELECT agent_id FROM sde_agent WHERE " + which, row -> row.getLong(1));
        double standing = best;
        for (long agent : agents) {
            book.add(STANDINGS, pilot, agent, "agent", Book.cents(standing), book.now());
            standing -= step * book.between(0.5, 1.5);
        }
    }

    private Standings() {
    }
}
