package com.evefarm.pictures.account;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

final class Abyss {

    private static final int RUNS = 64;
    private static final Map<Integer, String> LOST = Map.of(23, "Lost to the timer", 51, "Neuts");
    private static final Map<Integer, String> NOTES = Map.of(5, "Three Leshaks in the last room");
    private static final List<String> LOOT = List.of("Triglavian Survey Database", "Zero-Point Condensate",
            "Crystalline Isogen-10");

    private enum Tier {

        RAGING(4, "Gila", 9e6, 34e6),
        CHAOTIC(5, "Gila", 26e6, 88e6),
        CATACLYSMIC(6, "Ikitursa", 48e6, 190e6);

        private final int number;
        private final String ship;
        private final double leastLoot;
        private final double mostLoot;

        Tier(int number, String ship, double leastLoot, double mostLoot) {
            this.number = number;
            this.ship = ship;
            this.leastLoot = leastLoot;
            this.mostLoot = mostLoot;
        }
    }

    static void write(Book book) {
        for (int run = 0; run < RUNS; run++) {
            Tier tier = book.any(Tier.RAGING, Tier.CHAOTIC, Tier.CHAOTIC, Tier.CHAOTIC, Tier.CATACLYSMIC);
            String weather = book.any("Dark", "Dark", "Exotic", "Exotic", "Gamma");
            boolean survived = !LOST.containsKey(run);
            double loot = survived ? Book.cents(book.between(tier.leastLoot, tier.mostLoot)) : 0;
            book.add("""
                    abyssal_run (id, character_id, started_at, duration_seconds, tier, weather, ship_type_id, ship_name,
                    survived, loot_value, filament_cost, notes, fleet)""",
                    run + 1, Pilot.TOVAN, book.ago(0.12 + run * 0.44 + book.between(0, 0.2)),
                    860 + book.chance().nextInt(290), tier.number, weather.toUpperCase(), book.type(tier.ship),
                    tier.ship, survived, loot, book.price(capitalized(tier) + " " + weather + " Filament"),
                    LOST.getOrDefault(run, NOTES.get(run)), "CRUISER");
            if (survived) {
                carryOut(book, run + 1, loot);
            }
        }
        String found = book.read("SELECT type_name, quantity FROM abyssal_run_loot WHERE run_id = 1",
                row -> row.getString(1) + "\t" + row.getInt(2)).stream().collect(Collectors.joining("\n"));
        book.add("abyssal_run_cargo (run_id, cargo_before, cargo_after)", 1,
                "Occult M\t1800\nMystic M\t900\nNanite Repair Paste\t120",
                "Occult M\t1310\nMystic M\t900\nNanite Repair Paste\t96\n" + found);
    }

    private static String capitalized(Tier tier) {
        return tier.name().charAt(0) + tier.name().substring(1).toLowerCase();
    }

    private static void carryOut(Book book, int run, double value) {
        double left = value;
        for (String item : LOOT) {
            double price = book.price(item);
            double part = left * book.between(0.3, 0.6);
            book.add("abyssal_run_loot (run_id, type_id, type_name, quantity, unit_price)", run, book.type(item), item,
                    Math.max(1, (int) (part / price)), price);
            left -= part;
        }
    }

    private Abyss() {
    }
}
