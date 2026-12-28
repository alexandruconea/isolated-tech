package com.evefarm.pictures.account;

import java.time.Instant;
import java.util.List;

final class Trades {

    private static final String ORDERS = """
            KESSA  | sell | Gila                                      | 5      | 12     | 1.00 | JITA    | 1.2  | best
            KESSA  | sell | Ishtar                                    | 3      | 8      | 1.01 | JITA    | 2.6  | outbid
            KESSA  | sell | Large Skill Injector                      | 2      | 5      | 1.00 | JITA    | 0.9  | best
            KESSA  | sell | Damage Control II                         | 186    | 500    | 1.02 | JITA    | 4.3  | outbid
            KESSA  | sell | Hobgoblin II                              | 2140   | 6000   | 0.99 | JITA    | 3.1  | best
            KESSA  | sell | Drone Damage Amplifier II                 | 94     | 250    | 1.00 | JITA    | 5.7  | best
            KESSA  | sell | Large Shield Extender II                  | 120    | 300    | 1.01 | JITA    | 6.2  | best
            KESSA  | sell | Vexor Navy Issue                          | 4      | 10     | 1.03 | DODIXIE | 7.4  | best
            KESSA  | sell | Warp Scrambler II                         | 88     | 200    | 1.05 | AMARR   | 8.8  |
            KESSA  | sell | Ballistic Control System II               | 61     | 150    | 1.04 | AMARR   | 9.1  | outbid
            KESSA  | buy  | Gila                                      | 4      | 10     | 0.93 | JITA    | 0.6  | best
            KESSA  | buy  | Skill Extractor                           | 3      | 6      | 0.96 | JITA    | 1.8  | outbid
            KESSA  | buy  | Nanite Repair Paste                       | 7400   | 20000  | 0.95 | JITA    | 2.2  | best
            KESSA  | buy  | Robotics                                  | 6200   | 10000  | 0.94 | JITA    | 3.9  |
            DMITRI | sell | Jaguar                                    | 9      | 20     | 1.01 | JITA    | 2.4  | best
            DMITRI | sell | Wolf                                      | 7      | 20     | 1.02 | JITA    | 2.4  | outbid
            DMITRI | buy  | Morphite                                  | 3800   | 8000   | 0.96 | JITA    | 4.6  | best
            NYX    | sell | Caldari Navy Medium Shield Booster        | 1      | 3      | 1.00 | JITA    | 3.3  | best
            NYX    | sell | Caldari Navy Light Missile Launcher       | 4      | 6      | 0.99 | JITA    | 5.2  | best
            NYX    | sell | Caldari Navy Mjolnir Heavy Assault Missile | 21000 | 40000  | 1.00 | JITA    | 6.4  | outbid
            SABLE  | sell | Compressed Scordite                       | 82000  | 200000 | 1.02 | JITA    | 1.7  | best
            TOVAN  | sell | Triglavian Survey Database                | 120    | 300    | 1.00 | JITA    | 0.8  |
            TOVAN  | sell | Unstable Large Shield Booster Mutaplasmid | 1      | 2      | 1.02 | JITA    | 11.0 | best
            """;
    private static final String GOODS_OF_KESSA = """
            Gila                             | 2
            Ishtar                           | 1
            Damage Control II                | 60
            Hobgoblin II                     | 700
            Drone Damage Amplifier II        | 30
            Large Shield Extender II         | 40
            Vexor Navy Issue                 | 2
            Jackdaw                          | 3
            Warp Scrambler II                | 40
            Ballistic Control System II      | 40
            50MN Microwarpdrive II           | 30
            Multispectrum Shield Hardener II | 40
            Nanite Repair Paste              | 1500
            Skill Extractor                  | 1
            Large Skill Injector             | 1
            """;
    private static final String CONTRACTS = """
            KESSA  | courier       | in_progress | Jita to Amarr, 4 day              | 0     | 24m  | 3.2b | 58200  \
            | JITA     | AMARR    | 1.4  | 2 Gila, 20 Drone Damage Amplifier II
            KESSA  | item_exchange | outstanding | Golem, mission fit                | 2.34b | 0    | 0    | 470000 \
            | JITA     | JITA     | 0.7  | Golem, Bastion Module I, Large Micro Jump Drive
            DMITRI | courier       | outstanding | Minerals to the yard              | 0     | 9.5m | 1.1b | 312000 \
            | JITA     | YARD     | 0.3  | 9000000 Tritanium, 2100000 Pyerite
            DMITRI | item_exchange | finished    | 20 Jaguar, 20 Wolf                | 940m  | 0    | 0    | 109000 \
            | YARD     | YARD     | 4.2  | 20 Jaguar, 20 Wolf
            NYX    | item_exchange | finished    | Raven Navy Issue, no rigs         | 610m  | 0    | 0    | 486000 \
            | MOTSU    | MOTSU    | 6.9  | Raven Navy Issue
            SABLE  | item_exchange | finished    | Ore buyback, week 51              | 486m  | 0    | 0    | 61000  \
            | REFINERY | REFINERY | 7.5  | 180000 Compressed Scordite, 60000 Compressed Pyroxeres
            SABLE  | item_exchange | outstanding | Ore buyback, week 52              | 512m  | 0    | 0    | 64800  \
            | REFINERY | REFINERY | 0.4  | 210000 Compressed Scordite, 32000 Compressed Kernite
            TOVAN  | auction       | outstanding | Gravid Damage Control Mutaplasmid | 120m  | 0    | 0    | 1      \
            | JITA     | JITA     | 1.1  | Gravid Damage Control Mutaplasmid
            KESSA  | courier       | finished    | Dodixie restock                   | 0     | 16m  | 1.4b | 41800  \
            | JITA     | DODIXIE  | 9.8  | 2 Ishtar, 3000 Hobgoblin II
            KESSA  | courier       | finished    | Jita to Amarr, 4 day              | 0     | 22m  | 2.9b | 57600  \
            | JITA     | AMARR    | 12.6 | 200 Warp Scrambler II, 150 Ballistic Control System II
            NYX    | item_exchange | finished    | Navy missiles in bulk             | 88m   | 0    | 0    | 2100   \
            | JITA     | JITA     | 14.0 | 20000 Caldari Navy Scourge Cruise Missile, \
            20000 Caldari Navy Inferno Cruise Missile
            DMITRI | courier       | finished    | Fuel blocks                       | 0     | 4.2m | 640m | 91000  \
            | JITA     | YARD     | 15.3 | 18000 Nitrogen Fuel Block
            TOVAN  | item_exchange | finished    | Stratios, fitted                  | 310m  | 0    | 0    | 101000 \
            | OSMON    | OSMON    | 18.1 | Stratios
            KESSA  | item_exchange | expired     | Three Ishtar hulls                | 690m  | 0    | 0    | 348000 \
            | AMARR    | AMARR    | 24.0 | 3 Ishtar
            """;
    private static final double SALES_TAX = 0.0337;
    private static final double BROKER_FEE = 0.0113;
    private static final double SMALLEST_FEE = 100;
    private static final long FIRST_ORDER = 6_990_000_000L;
    private static final long FIRST_TRANSACTION = 6_300_000_000L;
    private static final long FIRST_CONTRACT = 218_400_100L;

    private final Book book;
    private final Journals journals;
    private long transaction = FIRST_TRANSACTION;

    Trades(Book book, Journals journals) {
        this.book = book;
        this.journals = journals;
    }

    void write() {
        List<Row> orders = Row.of(ORDERS);
        for (int i = 0; i < orders.size(); i++) {
            order(FIRST_ORDER + i, orders.get(i));
        }
        List<Row> goods = Row.of(GOODS_OF_KESSA);
        for (int i = 0; i < 210; i++) {
            Row good = goods.get(book.chance().nextInt(goods.size()));
            boolean buys = book.happens(0.4);
            trade(Pilot.KESSA, book.ago(book.between(0.05, 29.5)), good.text(0),
                    1 + book.chance().nextInt(good.whole(1)),
                    buys ? book.between(0.86, 0.93) : book.between(0.98, 1.04), buys,
                    book.any(Place.JITA, Place.JITA, Place.JITA, Place.JITA, Place.AMARR, Place.DODIXIE));
        }
        for (int i = 0; i < 46; i++) {
            sell(Pilot.DMITRI, book.ago(book.between(0.1, 29)),
                    book.any("Jaguar", "Wolf", "Damage Control II", "Hobgoblin II"), 1 + book.chance().nextInt(6));
        }
        for (int i = 0; i < 34; i++) {
            sell(Pilot.TOVAN, book.ago(book.between(0.1, 29)), "Triglavian Survey Database",
                    20 + book.chance().nextInt(90));
        }
        for (int i = 0; i < 16; i++) {
            sell(Pilot.SABLE, book.ago(book.between(0.1, 29)), book.any("Compressed Scordite", "Compressed Pyroxeres",
                    "Compressed Plagioclase"), 9000 + book.chance().nextInt(40_000));
        }
        List<Row> contracts = Row.of(CONTRACTS);
        for (int i = 0; i < contracts.size(); i++) {
            contract(FIRST_CONTRACT + i, contracts.get(i));
        }
    }

    private void order(long id, Row row) {
        Pilot pilot = row.pilot(0);
        boolean buys = row.text(1).equals("buy");
        double price = Book.cents(book.price(row.text(2)) * row.number(5));
        Instant issued = book.ago(row.number(7));
        book.add("""
                market_order_current (character_id, order_id, type_id, is_buy_order, price, volume_remain, volume_total,
                escrow, location_id, issued, duration, state, fetched_at, range, min_volume)""",
                pilot, id, book.type(row.text(2)), buys, price, row.whole(3), row.whole(4),
                buys ? Book.cents(price * row.whole(3)) : null, row.place(6), issued, 90, "active", book.now(),
                buys ? "station" : "region", 1);
        journals.pay(pilot, issued, "brokers_fee", Math.max(SMALLEST_FEE, price * row.whole(4) * BROKER_FEE),
                People.CALDARI_NAVY, "");
        if (row.textOrNull(8) != null) {
            boolean outbid = row.text(8).equals("outbid");
            double others = outbid == buys ? 1.012 : outbid ? 0.988 : buys ? 0.97 : 1.03;
            book.add("order_competition (order_id, character_id, best_price, outbid, checked_at)", id, pilot,
                    Book.cents(price * others), outbid, book.ago(0.004));
        }
    }

    void sell(Pilot pilot, Instant at, String item, int quantity) {
        trade(pilot, at, item, quantity, book.between(0.98, 1.03), false, Place.JITA);
    }

    private void trade(Pilot pilot, Instant at, String item, int quantity, double share, boolean buys, Place place) {
        double price = Book.cents(book.price(item) * share);
        long other = People.stranger(book);
        book.add("""
                wallet_transaction (character_id, transaction_id, date, type_id, quantity, price, client_id,
                location_id, is_buy, is_personal)""",
                pilot, transaction++, at, book.type(item), quantity, price, other, place, buys, true);
        if (buys) {
            journals.pay(pilot, at, "market_transaction", price * quantity, other, "");
        } else {
            journals.receive(pilot, at, "market_transaction", price * quantity, other, "");
            journals.pay(pilot, at, "transaction_tax", price * quantity * SALES_TAX, People.TAX_OFFICE, "");
        }
    }

    private void contract(long id, Row row) {
        Pilot pilot = row.pilot(0);
        double days = row.number(10);
        boolean courier = row.text(1).equals("courier");
        boolean finished = row.text(2).equals("finished");
        boolean taken = finished || row.text(2).equals("in_progress");
        long taker = taken ? People.stranger(book) : 0;
        Instant completed = finished ? book.ago(days - 0.8) : null;
        book.add("""
                character_contract (character_id, contract_id, type, status, title, price, reward, collateral, volume,
                start_location_id, end_location_id, date_issued, date_expired, date_completed, for_corporation,
                issuer_id, assignee_id, acceptor_id, items_status)""",
                pilot, id, row.text(1), row.text(2), row.text(3), row.number(4), row.number(5), row.number(6),
                row.number(7), row.place(8), row.place(9), book.ago(days), book.ago(days - 14), completed, false, pilot,
                courier || row.text(3).startsWith("Ore") ? Pilot.CORPORATION : 0, taker, "saved");
        int record = 1;
        for (Stack stack : Stack.of(row.text(11))) {
            book.add("character_contract_item (character_id, contract_id, record_id, type_id, quantity, is_included)",
                    pilot, id, record++, book.type(stack.item()), stack.quantity(), true);
        }
        if (finished && courier) {
            journals.pay(pilot, completed, "contract_reward", row.number(5), taker, "");
        } else if (finished) {
            journals.receive(pilot, completed, "contract_price", row.number(4), taker, "");
        }
    }
}
