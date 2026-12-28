package com.evefarm.pictures.account;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class Hunts {

    private static final String OFFICERS = """
            Estamel Tharchon | 6.2  | Tama    | 32.4m | Estamel's Modified Shield Boost Amplifier, \
            Estamel Tharchon's Tag, Estamel's Modified Co-Processor | Belt 3, warped in at the end of the round
            Vepas Minimala   | 19.4 | Hakonen | 28.6m | Vepas' Modified Ballistic Control System, \
            Vepas Minimala's Tag |
            Kaikka Peunato   | 41.1 | Tama    | 21m   | Kaikka's Modified Multispectrum Shield Hardener, \
            Kaikka Peunato's Tag |
            Thon Eney        | 63.7 | Hakonen | 24.4m | Thon Eney's Tag | Only the tag
            """;
    private static final String ESCORT = """
            Guristas Extinguisher       | 850k
            Guristas Usurper            | 940k
            Guristas Massacrer          | 720k
            Guristas Eradicator         | 1.02m
            Dread Guristas Conquistador | 4.1m
            Dire Guristas Inferno       | 62k
            Dire Guristas Mortifier     | 55k
            Dire Guristas Saboteur      | 26k
            """;
    private static final int FIGHTS = 42;
    private static final int BELTS = 6;

    private final Book book;
    private final List<Row> escort = new ArrayList<>(Row.of(ESCORT));
    private int fight;

    private Hunts(Book book) {
        this.book = book;
    }

    static void write(Book book) {
        Hunts hunts = new Hunts(book);
        for (int i = 0; i < FIGHTS; i++) {
            hunts.fight(book.ago(0.6 + (i + book.between(0, 0.6)) * 1.8),
                    book.any("Tama", "Tama", "Hakonen", "Uemisaisen"));
        }
        Row.of(OFFICERS).forEach(hunts::officer);
        for (String system : List.of("Tama", "Hakonen", "Uemisaisen")) {
            for (int belt = 1; belt <= BELTS; belt++) {
                book.add("asteroid_belt_cache (solar_system, belt_id, belt_name)", system,
                        book.system(system) * 10 + belt, "Asteroid Belt " + belt);
            }
        }
    }

    private Instant fight(Instant start, String system) {
        Instant end = start.plusSeconds(260 + book.chance().nextInt(900));
        book.add("combat_encounter (id, character_id, log_file, started_at, ended_at, solar_system)", ++fight,
                Pilot.TOVAN, "hunt" + fight + ".txt", start, end, system);
        Collections.shuffle(escort, book.chance());
        for (Row npc : escort.subList(0, 2 + book.chance().nextInt(4))) {
            int kills = 1 + book.chance().nextInt(4);
            seen(npc.text(0), start, end, kills, npc.number(1) * kills, 9_000 * kills + book.chance().nextInt(30_000),
                    book.chance().nextInt(6_000));
            for (int kill = 1; kill <= kills; kill++) {
                Kills.add(book, Pilot.TOVAN, end.minusSeconds(book.chance().nextInt(200)), npc.text(0), kill, system,
                        npc.number(1));
            }
        }
        return end;
    }

    private void seen(String npc, Instant from, Instant to, int kills, double bounty, long dealt, long taken) {
        book.add("""
                combat_encounter_npc (encounter_id, npc_name, first_seen_at, last_seen_at, last_kill_at, kills, bounty,
                damage_dealt, damage_taken)""", fight, npc, from, to, to, kills, Book.cents(bounty), dealt, taken);
    }

    private void officer(Row row) {
        String name = row.text(0);
        String system = row.text(2);
        double bounty = row.number(3);
        Instant start = book.ago(row.number(1));
        Instant end = fight(start, system);
        seen(name, start, end, 1, bounty, 186_000, 42_000);
        Kills.add(book, Pilot.TOVAN, end, name, 1, system, bounty);
        long type = book.number("SELECT type_id FROM sde_npc_type WHERE type_name = ?", name).longValue();
        book.add("""
                officer_sighting (character_id, officer_name, first_seen_at, belt, notes, payout_at, payout_amount,
                payout_reason, payout_description)""",
                Pilot.TOVAN, name, start, "Asteroid Belt " + (1 + book.chance().nextInt(BELTS)), row.textOrNull(5),
                end.plusSeconds(900), bounty, type + ": 1",
                "[r] Tovan Reyes got bounty prizes for killing pirates in " + system);
        for (Stack drop : Stack.of(row.text(4))) {
            book.add("""
                    officer_drop (character_id, officer_name, first_seen_at, type_id, type_name, quantity, unit_price,
                    added_at)""", Pilot.TOVAN, name, start, book.type(drop.item()), drop.item(), drop.quantity(),
                    book.price(drop.item()), end);
        }
    }
}
