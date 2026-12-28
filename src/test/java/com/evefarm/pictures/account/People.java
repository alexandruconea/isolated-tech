package com.evefarm.pictures.account;

import com.evefarm.auth.OAuthConfig;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class People {

    static final long CALDARI_NAVY = 1_000_035;
    static final long SISTERS_OF_EVE = 1_000_130;
    static final long CONCORD = 1_000_125;
    static final long TAX_OFFICE = 1_000_132;
    private static final long FIRST_STRANGER = 91_000_000;
    private static final List<String> STRANGERS = List.of("Kara Marshwick", "Joss Dahlgrenn", "Vell Ossianne",
            "Ansa Kynemark", "Brann Varrowe", "Tykki Tamsinard", "Oren Kestermoor", "Lio Farrendal", "Maud Ekkelund",
            "Sten Orravik", "Ivo Lathamere", "Runa Celestrine", "Dace Morrowick", "Elka Vintervale", "Corin Hasklund");
    private static final Map<Pilot, String> ROLES = Map.of(
            Pilot.DMITRI, "Director,Accountant,Factory_Manager,Trader", Pilot.KESSA, "Trader");
    private static final String NAMES = "entity_name_cache (entity_id, name, category, cached_at)";

    static void write(Book book) {
        String scopes = Stream.of(OAuthConfig.SCOPES, OAuthConfig.CORPORATION_SCOPES).flatMap(List::stream)
                .distinct().collect(Collectors.joining(" "));
        for (Pilot pilot : Pilot.values()) {
            book.add("characters (character_id, character_name, corporation_id, scopes, added_at, enabled, owner_hash)",
                    pilot, pilot.fullName(), Pilot.CORPORATION, scopes, book.ago(420 - pilot.ordinal() * 30), true,
                    "owner" + pilot.ordinal());
            book.add(NAMES, pilot, pilot.fullName(), "character", book.now());
            book.add("corporation_access (character_id, corporation_id, roles, checked_at)", pilot, Pilot.CORPORATION,
                    ROLES.getOrDefault(pilot, ""), book.now());
        }
        for (int i = 0; i < STRANGERS.size(); i++) {
            book.add(NAMES, FIRST_STRANGER + i, STRANGERS.get(i), "character", book.now());
        }
        book.add("corporation (corporation_id, name, ticker)", Pilot.CORPORATION, "Quiet Harbor Industries", "QHI");
        book.add(NAMES, Pilot.CORPORATION, "Quiet Harbor Industries", "corporation", book.now());
        book.add(NAMES, TAX_OFFICE, "Secure Commerce Commission", "corporation", book.now());
        nameFromAgents(book, "corporation_id", "corporation_name", "corporation");
        nameFromAgents(book, "faction_id", "faction_name", "faction");
        nameFromAgents(book, "agent_id", "agent_name", "character");
    }

    private static void nameFromAgents(Book book, String id, String name, String category) {
        book.change("INSERT OR IGNORE INTO " + NAMES + " SELECT DISTINCT " + id + ", " + name
                + ", ?, ? FROM sde_agent WHERE " + id + " IS NOT NULL AND " + name + " IS NOT NULL",
                category, book.now());
    }

    static long stranger(Book book) {
        return FIRST_STRANGER + book.chance().nextInt(STRANGERS.size());
    }

    private People() {
    }
}
