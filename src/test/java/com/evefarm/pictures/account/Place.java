package com.evefarm.pictures.account;

enum Place {

    JITA("Jita", "Jita IV - Moon 4 - Caldari Navy Assembly Plant"),
    AMARR("Amarr", "Amarr VIII (Oris) - Emperor Family Academy"),
    DODIXIE("Dodixie", "Dodixie IX - Moon 20 - Federation Navy Assembly Plant"),
    MOTSU("Motsu", "Motsu VII - Moon 6 - Caldari Navy Logistic Support"),
    OSMON("Osmon", "Osmon II - Moon 1 - Sisters of EVE Bureau"),
    YARD("Perimeter", "Perimeter - Quiet Harbor Yard", "Azbel"),
    REFINERY("Osmon", "Osmon - Quiet Harbor Refinery", "Athanor");

    private static final long FIRST_STRUCTURE = 1_040_278_453_044L;

    private final String system;
    private final String fullName;
    private final String structure;

    Place(String system, String fullName) {
        this(system, fullName, null);
    }

    Place(String system, String fullName, String structure) {
        this.system = system;
        this.fullName = fullName;
        this.structure = structure;
    }

    long id(Book book) {
        return structure != null ? FIRST_STRUCTURE + ordinal()
                : book.number("SELECT station_id FROM sde_map_station WHERE name = ?", fullName).longValue();
    }

    void write(Book book) {
        long id = id(book);
        Object type = structure != null ? book.type(structure)
                : book.number("SELECT type_id FROM sde_map_station WHERE station_id = ?", id);
        book.add("location_cache (location_id, name, location_type, system_id, cached_at, type_id, looked_up_at)",
                id, fullName, structure == null ? "station" : "structure", book.system(system), book.now(), type,
                book.now());
    }
}
