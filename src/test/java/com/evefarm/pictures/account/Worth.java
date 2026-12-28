package com.evefarm.pictures.account;

import java.util.Random;

final class Worth {

    private static final String SHARES = """
            NYX    | 1.94b | 0     | 0     | 0
            KESSA  | 260m  | 110m  | 2.34b | 3.2b
            DMITRI | 810m  | 1.86b | 0     | 1.1b
            SABLE  | 290m  | 0     | 512m  | 0
            TOVAN  | 1.12b | 0     | 120m  | 0
            """;
    private static final int DAYS = 210;
    private static final double ISK_PER_POINT = 1_000;

    static void write(Book book) {
        double[] grown = growth(book.chance());
        for (Row share : Row.of(SHARES)) {
            Pilot pilot = share.pilot(0);
            double assets = sum(book, "SELECT TOTAL(total_value) FROM asset_current WHERE character_id = ?", pilot);
            double selling = sum(book, "SELECT TOTAL(price * volume_remain) FROM market_order_current "
                    + "WHERE NOT is_buy_order AND character_id = ?", pilot);
            double escrow = sum(book, "SELECT TOTAL(escrow) FROM market_order_current WHERE character_id = ?", pilot);
            double points = ISK_PER_POINT * sum(book, "SELECT TOTAL(loyalty_points) FROM character_loyalty_points "
                    + "WHERE corporation_id = 1000035 AND character_id = ?", pilot);
            for (int day = DAYS; day >= 0; day--) {
                double part = grown[DAYS - day];
                double[] values = {
                        pilot.wallet() * part * near(book, day, 0.02),
                        assets * part * near(book, day, 0.01),
                        share.number(1) * (day > 140 ? 0.6 : 1),
                        selling * part * near(book, day, 0.04),
                        escrow * near(book, day, 0.08),
                        share.number(2) * near(book, day, 0.1),
                        share.number(4) * part,
                        share.number(3) * part,
                        points * (0.35 + 0.65 * part)};
                double total = 0;
                for (int i = 0; i < values.length; i++) {
                    values[i] = Book.cents(values[i]);
                    total += values[i];
                }
                book.add("""
                        tracker_snapshot (character_id, captured_at, wallet_balance, assets_value, implants_value,
                        sell_orders_value, escrow_value, manufacturing_value, contract_collateral_value,
                        contracts_value, lp_value, escrow_to_cover_value, skill_points, skill_point_value,
                        total_value)""",
                        pilot, day == 0 ? book.ago(0.014) : book.at(day, 8), values[0], values[1], values[2], values[3],
                        values[4], values[5], values[6], values[7], values[8], 0,
                        40_000_000 + pilot.ordinal() * 9_000_000 + (DAYS - day) * 41_000, 0, Book.cents(total));
            }
        }
    }

    private static double[] growth(Random chance) {
        double[] grown = new double[DAYS + 1];
        for (int day = 1; day <= DAYS; day++) {
            double step = Math.max(-0.35, 0.5 + chance.nextGaussian() * 0.55);
            grown[day] = grown[day - 1] + (day % 37 == 0 ? 6 * step : step);
        }
        double all = grown[DAYS];
        for (int day = 0; day <= DAYS; day++) {
            grown[day] = 0.46 + 0.54 * grown[day] / all;
        }
        return grown;
    }

    private static double near(Book book, int day, double spread) {
        return day == 0 ? 1 : 1 + book.between(-spread, spread);
    }

    private static double sum(Book book, String sql, Pilot pilot) {
        return book.number(sql, pilot).doubleValue();
    }

    private Worth() {
    }
}
