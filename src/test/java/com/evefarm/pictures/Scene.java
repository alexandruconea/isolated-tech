package com.evefarm.pictures;

import java.util.List;
import java.util.function.Consumer;

record Scene(String name, String page, int width, int height, Consumer<Hands> steps) {

    private static final Consumer<Hands> NOTHING = hands -> {
    };
    private static final Consumer<Hands> THREE_MONTHS = hands -> hands.choose("3 Months").press("Show");
    private static final Consumer<Hands> GILA = hands -> hands.type("Search the market", "Gila").pick("Gila");
    private static final Consumer<Hands> BEST_OFFERS = hands -> hands.press("Show Offers").mostFirst("ISK/LP (Sell)");
    private static final Consumer<Hands> WHERE_EVERYONE_IS = hands -> hands.press("My characters")
            .press("Thera and Turnur");
    private static final Consumer<Hands> ROUTE = hands -> hands.tab("Route").type("Start system", "Jita")
            .type("Destination", "Amarr");

    static final List<Scene> OF_THE_GUIDE = List.of(
            new Scene("values", "group.values/values", 1200, 700, NOTHING),
            new Scene("tracker", "group.values/tracker", 1200, 760, THREE_MONTHS),
            new Scene("forecast", "group.values/forecast", 1200, 760, NOTHING),
            new Scene("assets", "group.values/assets", 1200, 760, hands -> hands.row(1, 1)),
            new Scene("journal", "group.wallet/journal", 1200, 700, NOTHING),
            new Scene("filters", "group.wallet/journal", 1200, 560, hands -> hands.press("Filters").choose("Type")
                    .type(2, "mission").press("+").choose("Amount", 2).choose("Greater Than", 2).type(3, "3m")),
            new Scene("transactions", "group.wallet/transactions", 1200, 700, NOTHING),
            new Scene("market-orders", "group.wallet/marketOrders", 1200, 700, NOTHING),
            new Scene("contracts", "group.wallet/contracts", 1200, 640, NOTHING),
            new Scene("market", "market", 1280, 780, GILA),
            new Scene("lp-offers", "lpStore/offers", 1200, 760, BEST_OFFERS),
            new Scene("lp-purchases", "lpStore/purchases", 1200, 760, NOTHING),
            new Scene("lp-per-day", "lpStore/lpPerDay", 1200, 760, NOTHING),
            new Scene("lp-report", "lpStore/report", 1200, 760, hands -> hands.press("The week before")),
            new Scene("npc-kills", "kills/allKills", 1200, 760, NOTHING),
            new Scene("officers", "kills/officers", 1360, 760, hands -> hands.row(1, 0).divide(2, 840)),
            new Scene("spawns", "kills/spawns", 1200, 760, hands -> hands.row(1, 0)),
            new Scene("abyss", "abyss", 1200, 820, hands -> hands.choose("Tovan Reyes")),
            new Scene("map", "map", 1200, 760, WHERE_EVERYONE_IS),
            new Scene("map-system", "map", 1200, 760, hands -> hands.type("Find a system", "Motsu")),
            new Scene("map-route", "map", 1200, 760, ROUTE),
            new Scene("map-jump", "map", 1200, 860, hands -> hands.tab("Jump").type("Start system", "Jita")
                    .type("Destination", "Amarr")),
            new Scene("industry-calculator", "group.industry/industry", 1200, 860, NOTHING),
            new Scene("what-to-build", "group.industry/whatToBuild", 1280, 760, NOTHING),
            new Scene("industry-jobs", "group.industry/industryJobs", 1200, 640, NOTHING),
            new Scene("blueprints", "group.industry/blueprints", 1200, 700, NOTHING),
            new Scene("colonies", "group.planets/planetary", 1200, 860, NOTHING),
            new Scene("planet-planner", "group.planets/planetPlanner", 1200, 760, NOTHING),
            new Scene("planet-plan", "group.planets/planetPlanner", 1200, 860, hands -> hands.open("Nuclear Reactors")),
            new Scene("schematics", "group.planets/planetSchema", 1200, 860,
                    hands -> hands.type("Find a planet", "Robotics")),
            new Scene("what-to-mine", "group.mining/oreValues", 1200, 760, NOTHING),
            new Scene("refining", "group.mining/refining", 1200, 760, hands -> hands.type(1, """
                    184000 Compressed Scordite
                    96000 Compressed Pyroxeres
                    41000 Compressed Kernite""")),
            new Scene("price-history", "group.mining/priceHistory", 1200, 820, NOTHING),
            new Scene("compare-markets", "group.mining/compareMarkets", 1200, 700, NOTHING),
            new Scene("mining-ledger", "group.mining/mining", 1200, 760, NOTHING),
            new Scene("standings", "group.standings/standings", 1400, 720, NOTHING),
            new Scene("agents", "group.standings/agents", 1200, 640, hands -> hands.type(1, "Caldari Navy")),
            new Scene("skills", "skills/skills", 1200, 760, NOTHING),
            new Scene("clones", "skills/clones", 1200, 820, NOTHING));

    static final List<Scene> OF_INTEL = List.of(new Scene("map-intel", "map", 1200, 760,
            hands -> hands.type("Find a system", "Tama").tab("Intel")));

    static final List<Scene> OF_THE_GIF = List.of(
            small("values", "group.values/values", NOTHING),
            small("tracker", "group.values/tracker", THREE_MONTHS),
            small("market", "market", GILA),
            small("price-history", "group.mining/priceHistory", NOTHING),
            small("lp-offers", "lpStore/offers", BEST_OFFERS),
            small("abyss", "abyss", hands -> hands.choose("Tovan Reyes")),
            small("map", "map", WHERE_EVERYONE_IS),
            small("map-route", "map", ROUTE),
            small("what-to-build", "group.industry/whatToBuild", NOTHING),
            small("colonies", "group.planets/planetary", NOTHING),
            small("schematics", "group.planets/planetSchema",
                    hands -> hands.type("Find a planet", "Hermetic Membranes")),
            small("what-to-mine", "group.mining/oreValues", NOTHING),
            small("skills", "skills/skills", NOTHING));

    static final List<Scene> OF_THE_THEMES = List.of(small("tracker", "group.values/tracker", THREE_MONTHS));

    private static Scene small(String name, String page, Consumer<Hands> steps) {
        return new Scene(name, page, 1000, 640, steps);
    }
}
