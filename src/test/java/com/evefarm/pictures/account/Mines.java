package com.evefarm.pictures.account;

import java.time.LocalDate;
import java.util.List;

final class Mines {

    private static final List<String> ORES = List.of("Scordite", "Pyroxeres", "Plagioclase", "Kernite", "Omber",
            "Veldspar");
    private static final List<String> SYSTEMS = List.of("Osmon", "Korsiki", "Isanamo", "Uemisaisen");
    private static final int DAYS = 75;

    static void write(Book book) {
        for (String system : SYSTEMS) {
            book.add("location_cache (location_id, name, location_type, system_id, cached_at, looked_up_at)",
                    book.system(system), system, "solar_system", book.system(system), book.now(), book.now());
        }
        for (int daysAgo = 0; daysAgo < DAYS; daysAgo++) {
            if (daysAgo > 0 && book.happens(0.25)) {
                continue;
            }
            LocalDate day = book.day(daysAgo);
            for (String ore : ORES) {
                if (book.happens(0.4)) {
                    mine(book, Pilot.SABLE, day, book.any("Osmon", "Osmon", "Korsiki", "Isanamo"), ore, 21_000, 74_000);
                }
            }
            if (book.happens(0.25)) {
                mine(book, Pilot.SABLE, day, "Uemisaisen", "Blue Ice", 40, 120);
            }
            if (book.happens(0.33)) {
                mine(book, Pilot.DMITRI, day, "Osmon", book.any("Scordite", "Kernite"), 9_000, 26_000);
            }
        }
    }

    private static void mine(Book book, Pilot pilot, LocalDate day, String system, String ore, int least, int more) {
        book.add("mining_ledger (character_id, date, solar_system_id, type_id, quantity, updated_at)", pilot, day,
                book.system(system), book.type(ore), least + book.chance().nextInt(more), book.now());
    }

    private Mines() {
    }
}
