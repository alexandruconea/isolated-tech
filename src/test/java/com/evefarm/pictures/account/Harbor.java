package com.evefarm.pictures.account;

import java.util.List;

final class Harbor {

    private static final String DIVISIONS = """
            Minerals   | Master Wallet | 6.84b
            Components | Buyback       | 1.21b
            Ships      | Industry      | 3.37b
            Buyback    | Fuel          | 420m
            Fuel       | Reserve       | 9.5b
            Members    |               | 0
            Directors  |               | 0
            """;
    private static final String THINGS = """
            1 | 92000000 Tritanium, 24000000 Pyerite, 6100000 Mexallon, 1240000 Isogen, 31000 Megacyte, 14200 Morphite
            2 | 8800 Crystalline Carbonide Armor Plate, 6100 Titanium Diborite Armor Plate, \
            4200 Nanoelectrical Microprocessor
            3 | Orca, Charon
            4 | 640000 Compressed Scordite, 118000 Compressed Kernite, 4200 Compressed Blue Ice
            5 | 64000 Nitrogen Fuel Block, 41000 Oxygen Fuel Block
            """;
    private static final String BLUEPRINTS = """
            Orca     | 10 | 20 |
            Charon   | 10 | 20 |
            Hulk     | 3  | 6  | 2
            Mackinaw | 3  | 6  | 2
            """;
    private static final long FIRST_ITEM = 1_045_000_000_000L;
    private static final long FIRST_ENTRY = 22_800_000_000L;
    private static final long FIRST_ORDER = 6_995_000_000L;
    private static final long JOB = 598_200_001L;
    private static final int DAYS = 120;
    private static final int ENTRIES = 60;

    static void write(Book book) {
        List<Row> divisions = Row.of(DIVISIONS);
        double wallets = 0;
        for (int i = 0; i < divisions.size(); i++) {
            Row division = divisions.get(i);
            wallets += division.number(2);
            String names = "corporation_division (corporation_id, kind, division, name)";
            book.add(names, Pilot.CORPORATION, "hangar", i + 1, division.text(0));
            book.add(names, Pilot.CORPORATION, "wallet", i + 1, division.textOrNull(1));
            book.add("corporation_wallet (corporation_id, division, balance, updated_at)", Pilot.CORPORATION, i + 1,
                    division.number(2), book.now());
        }
        history(book, wallets, things(book));
        journal(book, divisions);
        order(book, 0, 3, "Orca", 1.02, 2, 3, false, 3.1);
        order(book, 1, 2, "Compressed Blue Ice", 0.93, 8_200, 20_000, true, 5.4);
        blueprints(book);
    }

    private static double things(Book book) {
        long item = FIRST_ITEM;
        double worth = 0;
        for (Row hangar : Row.of(THINGS)) {
            for (Stack stack : Stack.of(hangar.text(1))) {
                double price = book.price(stack.item());
                worth += price * stack.quantity();
                book.add("""
                        corporation_asset (corporation_id, item_id, type_id, quantity, location_id, location_flag,
                        is_singleton, is_blueprint_copy, unit_price, total_value, fetched_at)""",
                        Pilot.CORPORATION, item++, book.type(stack.item()), stack.quantity(), Place.YARD,
                        "CorpSAG" + hangar.text(0), false, false, price, Book.cents(price * stack.quantity()),
                        book.now());
            }
        }
        return worth;
    }

    private static void history(Book book, double wallets, double things) {
        for (int day = DAYS; day >= 0; day--) {
            double grown = 0.55 + 0.45 * (DAYS - day) / DAYS + Math.sin(day / 7.0) * 0.02;
            double wallet = wallets * grown;
            double assets = things * (0.7 + 0.3 * grown);
            double selling = 1.9e9 * grown;
            double escrow = 6e8;
            double building = 1.1e9 * grown;
            book.add("""
                    corporation_snapshot (corporation_id, day, captured_at, wallet_balance, assets_value,
                    sell_orders_value, escrow_value, escrow_to_cover_value, manufacturing_value,
                    contract_collateral_value, contracts_value, total_value)""",
                    Pilot.CORPORATION, book.day(day), book.at(day, 8), wallet, assets, selling, escrow, 0, building, 0,
                    0, wallet + assets + selling + escrow + building);
        }
    }

    private static void journal(Book book, List<Row> divisions) {
        for (int i = 0; i < ENTRIES; i++) {
            boolean tax = i % 3 > 0;
            int division = tax ? 1 : 2;
            book.add("""
                    corporation_journal (corporation_id, division, entry_id, date, ref_type, amount, balance,
                    description, first_party_id, second_party_id)""",
                    Pilot.CORPORATION, division, FIRST_ENTRY - i, book.ago(i * 0.48 + 0.2),
                    tax ? "bounty_prizes" : "contract_price",
                    Book.cents(tax ? book.between(2e5, 3.4e6) : -book.between(4e6, 1.8e8)),
                    divisions.get(division - 1).number(2) - i * 1.1e6,
                    tax ? "[r] Nyx Halloran got bounty prizes for killing pirates in Motsu" : "",
                    tax ? People.CONCORD : Pilot.CORPORATION, tax ? Pilot.CORPORATION : Pilot.SABLE.id());
        }
    }

    private static void order(Book book, int nth, int division, String item, double share, int left, int total,
                              boolean buys, double days) {
        double price = Book.cents(book.price(item) * share);
        book.add("""
                corporation_market_order (corporation_id, order_id, wallet_division, type_id, is_buy_order, price,
                volume_remain, volume_total, escrow, location_id, issued, duration, state, range, min_volume,
                fetched_at)""",
                Pilot.CORPORATION, FIRST_ORDER + nth, division, book.type(item), buys, price, left, total,
                buys ? Book.cents(price * left) : null, Place.JITA, book.ago(days), 90, "active",
                buys ? "station" : "region", 1, book.now());
    }

    private static void blueprints(Book book) {
        List<Row> blueprints = Row.of(BLUEPRINTS);
        for (int i = 0; i < blueprints.size(); i++) {
            Row owned = blueprints.get(i);
            boolean original = owned.textOrNull(3) == null;
            book.add("""
                    corporation_blueprint (corporation_id, item_id, type_id, location_id, location_flag, quantity,
                    material_efficiency, time_efficiency, runs)""",
                    Pilot.CORPORATION, FIRST_ITEM + 1_000 + i, book.blueprintOf(owned.text(0)), Place.YARD, "CorpSAG2",
                    original ? Workbench.ORIGINAL : Workbench.COPY, owned.whole(1), owned.whole(2),
                    original ? Workbench.ORIGINAL : owned.whole(3));
        }
        book.add("""
                corporation_industry_job (corporation_id, job_id, installer_id, activity_id, status, blueprint_type_id,
                product_type_id, runs, cost, facility_id, output_location_id, start_date, end_date)""",
                Pilot.CORPORATION, JOB, Pilot.DMITRI, Workbench.BUILDING, "active", book.blueprintOf("Orca"),
                book.type("Orca"), 1, 2.1e7, Place.YARD, Place.YARD, book.ago(6.5), book.ago(-3));
    }

    private Harbor() {
    }
}
