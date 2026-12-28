package com.evefarm.pictures.account;

import java.time.Instant;

final class Kills {

    static void add(Book book, Pilot pilot, Instant at, String npc, int nth, String system, double bounty) {
        book.add("character_kills (character_id, killed_at, npc_name, occurrence, faction_label, solar_system, bounty)",
                pilot, at, npc, nth, "Guristas", system, Book.cents(bounty));
    }

    private Kills() {
    }
}
