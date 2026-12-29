package com.evefarm.service;

import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.service.PlanetTemplateFolder.Stored;

public final class PlanetTemplateFixtures {

    static final PlanetCatalog CATALOG = PlanetFixtures.everyRecipe();
    static final PlanetChains CHAINS = new PlanetChains(CATALOG);
    static final int ADVANCED = 2474;
    static final double GAP = 0.012;

    // two factories on either side of the launchpad
    public static final String COOLANT = """
            {"CmdCtrLv": 5, "Cmt": "Two Coolant factories", "Diam": 5820.0, "Pln": 2016,
             "P": [{"H": 0, "La": 1.5, "Lo": 0.000, "S": 9832, "T": 2474},
                   {"H": 0, "La": 1.5, "Lo": 0.024, "S": 9832, "T": 2474},
                   {"H": 0, "La": 1.5, "Lo": 0.012, "S": null, "T": 2544}],
             "L": [{"S": 3, "D": 1, "Lv": 0}, {"S": 3, "D": 2, "Lv": 0}],
             "R": [{"P": [3, 1], "T": 2390, "Q": 40}, {"P": [3, 1], "T": 3645, "Q": 40},
                   {"P": [3, 2], "T": 2390, "Q": 40}, {"P": [3, 2], "T": 3645, "Q": 40},
                   {"P": [1, 3], "T": 9832, "Q": 5}, {"P": [2, 3], "T": 9832, "Q": 5}]}
            """;

    // two extractors, a storage and two factories in a line; the extractors have no routes, as after
    // loading it in EVE
    public static final String WATER = """
            {"CmdCtrLv": 5, "Cmt": "Water for two", "Diam": 9000.0, "Pln": 2016,
             "P": [{"H": 10, "La": 1.6, "Lo": 0.000, "S": 2268, "T": 2848},
                   {"H": 8, "La": 1.6, "Lo": 0.024, "S": 2268, "T": 2848},
                   {"H": 0, "La": 1.6, "Lo": 0.012, "S": null, "T": 2541},
                   {"H": 0, "La": 1.612, "Lo": 0.012, "S": 3645, "T": 2473},
                   {"H": 0, "La": 1.624, "Lo": 0.012, "S": 3645, "T": 2473},
                   {"H": 0, "La": 1.636, "Lo": 0.012, "S": null, "T": 2544}],
             "L": [{"S": 1, "D": 3, "Lv": 0}, {"S": 2, "D": 3, "Lv": 0}, {"S": 3, "D": 4, "Lv": 1},
                   {"S": 4, "D": 5, "Lv": 0}, {"S": 5, "D": 6, "Lv": 0}],
             "R": [{"P": [3, 4], "T": 2268, "Q": 3000}, {"P": [3, 4, 5], "T": 2268, "Q": 3000},
                   {"P": [4, 5, 6], "T": 3645, "Q": 20}, {"P": [5, 6], "T": 3645, "Q": 20}]}
            """;

    static PlanetTemplate template(String json) {
        return PlanetTemplateFormat.read(json).orElseThrow();
    }

    static Stored stored(String fileName, String json) {
        return new Stored(fileName, json, template(json));
    }

    public static PlanetTemplateWork work(String json) {
        return new PlanetTemplateWork(template(json), CHAINS);
    }

    private PlanetTemplateFixtures() {
    }
}
