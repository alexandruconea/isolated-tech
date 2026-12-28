package com.evefarm.pictures.account;

import java.time.DayOfWeek;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Missions {

    private static final String PURCHASES = """
            Caldari Navy Medium Shield Booster          | 3 | 1    | 40500 | 16.2m | 127.77m | 41 | 0     | 1500 |
            Caldari Navy Light Missile Launcher         | 6 | 1    | 18000 | 7.2m  | 22.9m   | 34 | 0     | 1300 |
            Caldari Navy Heavy Assault Missile Launcher | 4 | 1    | 24000 | 9.6m  | 74.84m  | 34 | 0     | 1200 |
            Caldari Navy Mjolnir Heavy Assault Missile  | 9 | 5000 | 3000  | 3m    | 560k    | 22 | 0     | 1000 |
            Caldari Navy Scourge Cruise Missile         | 6 | 5000 | 4200  | 4.2m  | 950k    | 21 | 20000 | 700  \
            | ammo for the Golem
            Caldari Navy X-Large Shield Booster         | 2 | 1    | 60750 | 24.3m | 156.8m  | 12 | 0     | 1250 |
            Caldari Navy EM Shield Hardener             | 5 | 1    | 11250 | 4.5m  | 28.59m  | 11 | 0     | 900  |
            Caldari Navy Torpedo Launcher               | 3 | 1    | 30000 | 12m   | 73.22m  | 6  | 0     | 1150 |
            Caldari Navy Warp Scrambler                 | 2 | 1    | 14000 | 5.6m  | 44.9m   | 5  | 0     | 800  |
            Caldari Navy Medium Shield Booster          | 2 | 1    | 40500 | 16.2m | 127.77m | 3  | 0     | 1600 |
            """;
    private static final String SALES = """
            Caldari Navy Medium Shield Booster          | 1     | 27.3
            Caldari Navy Light Missile Launcher         | 2     | 20.4
            Caldari Navy Medium Shield Booster          | 1     | 18.6
            Caldari Navy Heavy Assault Missile Launcher | 1     | 15.2
            Caldari Navy Mjolnir Heavy Assault Missile  | 12000 | 12.7
            Caldari Navy Mjolnir Heavy Assault Missile  | 7000  | 6.1
            Caldari Navy EM Shield Hardener             | 2     | 4.2
            Caldari Navy X-Large Shield Booster         | 1     | 2.9
            """;
    private static final String PIRATES = """
            Dire Guristas Inferno       | 62k   | 30
            Dire Guristas Nullifier     | 58k   | 26
            Dire Guristas Killer        | 51k   | 24
            Dire Guristas Wrecker       | 24k   | 22
            Guristas Massacrer          | 720k  | 14
            Guristas Extinguisher       | 850k  | 10
            Guristas Usurper            | 940k  | 8
            Guristas Eradicator         | 1.02m | 7
            Guristas Obliterator        | 1.16m | 5
            Guristas Dismantler         | 1.24m | 4
            Guristas Conquistador       | 1.31m | 3
            Dread Guristas Exterminator | 1.9m  | 0.6
            """;
    private static final String POINTS =
            "loyalty_point_history (character_id, corporation_id, loyalty_points, recorded_at)";
    private static final int DAYS_OF_POINTS = 364;
    private static final int DAYS_OF_PAYMENTS = 90;
    private static final int DAYS_OF_KILLS = 45;
    private static final int KILLS_IN_A_ROOM = 9;
    private static final long FIRST_OFFER = 3_500;
    private static final long FORMER_CORPORATION = 1_000_182;
    private static final long FORMER_EMPLOYER = 1_000_051;

    private final class Balance {

        private final Pilot pilot;
        private final long corporation;
        private long points;

        private Balance(Pilot pilot, long corporation, long points) {
            this.pilot = pilot;
            this.corporation = corporation;
            this.points = points;
            save(book.ago(DAYS_OF_POINTS + 2));
        }

        private void change(long by, Instant at) {
            points += by;
            save(at.isAfter(book.now()) ? book.now() : at);
        }

        private void save(Instant at) {
            book.add(POINTS, pilot, corporation, points, at);
            book.add("character_loyalty_points (character_id, corporation_id, loyalty_points, fetched_at)", pilot,
                    corporation, points, book.now());
        }
    }

    private final Book book;
    private final Journals journals;
    private final Trades trades;
    private final List<Row> pirates = Row.of(PIRATES);
    private final double allPirates = pirates.stream().mapToDouble(pirate -> pirate.number(2)).sum();
    private final Map<Integer, Long> spentByDay = new HashMap<>();
    private List<Long> agents;

    Missions(Book book, Journals journals, Trades trades) {
        this.book = book;
        this.journals = journals;
        this.trades = trades;
    }

    void write() {
        agents = book.read("""
                SELECT agent_id FROM sde_agent WHERE corporation_id = ? AND level = 4 AND division_name = 'Security'
                AND solar_system_name IN ('Motsu', 'Perimeter', 'Saila') ORDER BY solar_system_name <> 'Motsu', agent_id
                LIMIT 5""", row -> row.getLong(1), People.CALDARI_NAVY);
        List<Row> purchases = Row.of(PURCHASES);
        for (int i = 0; i < purchases.size(); i++) {
            buy(i + 1, purchases.get(i));
        }
        for (Row sale : Row.of(SALES)) {
            trades.sell(Pilot.NYX, book.ago(sale.number(2)), sale.text(0), sale.whole(1));
        }
        live();
        for (Pilot pilot : Pilot.values()) {
            book.add("loyalty_point_check (character_id, checked_at, next_read_at)", pilot, book.now(),
                    book.ago(-0.03));
        }
    }

    private void buy(int id, Row row) {
        int times = row.whole(1);
        long points = (long) row.number(3) * times;
        spentByDay.merge(row.whole(6), points, Long::sum);
        book.add("""
                lp_purchase (purchase_id, character_id, corporation_id, corporation_name, offer_id, type_id, type_name,
                offers, units, lp_spent, isk_spent, other_cost, used_units, target_isk_per_lp, notes, purchased_at)""",
                id, Pilot.NYX, People.CALDARI_NAVY, "Caldari Navy", FIRST_OFFER + id, book.type(row.text(0)),
                row.text(0), times, times * row.whole(2), points, row.number(4) * times, row.number(5) * times,
                row.whole(7), row.number(8), row.textOrNull(9), book.ago(row.number(6)));
    }

    private void live() {
        Balance navy = new Balance(Pilot.NYX, People.CALDARI_NAVY, 120_300);
        Balance sisters = new Balance(Pilot.TOVAN, People.SISTERS_OF_EVE, 38_200);
        Balance concord = new Balance(Pilot.TOVAN, People.CONCORD, 21_800);
        new Balance(Pilot.KESSA, FORMER_CORPORATION, 12_400);
        new Balance(Pilot.DMITRI, FORMER_EMPLOYER, 26_700);
        for (int day = DAYS_OF_POINTS; day >= 0; day--) {
            long spent = spentByDay.getOrDefault(day,
                    day > DAYS_OF_KILLS && navy.points > 430_000 ? 210_000L + book.chance().nextInt(110_000) : 0L);
            if (spent > 0) {
                navy.change(-spent, book.at(day, 16));
            }
            if (sisters.points > 190_000) {
                sisters.change(-120_000, book.at(day, 15));
            }
            Instant at = day == 0 ? book.ago(0.142) : book.at(day, book.between(17, 18.5));
            for (int mission = missionsOf(day); mission > 0; mission--) {
                at = mission(day, at, navy);
            }
            if (day % 3 == 0 && book.happens(0.75)) {
                sisters.change(1_800 + book.chance().nextInt(5_400), book.at(day, 20));
            }
            if (day % 7 == 1) {
                concord.change(900 + book.chance().nextInt(2_600), book.at(day, 19));
            }
        }
    }

    private int missionsOf(int day) {
        if (day == 0) {
            return 3;
        }
        boolean weekend = book.day(day).getDayOfWeek().compareTo(DayOfWeek.FRIDAY) > 0;
        if (book.happens(weekend ? 0.12 : 0.3)) {
            return 0;
        }
        return weekend ? 3 + book.chance().nextInt(5) : 2 + book.chance().nextInt(3);
    }

    private Instant mission(int day, Instant start, Balance navy) {
        Instant at = start;
        for (int room = 0; room < 2; room++) {
            at = at.plusSeconds(700 + book.chance().nextInt(300));
            String system = book.any("Motsu", "Motsu", "Saila");
            if (day < DAYS_OF_PAYMENTS) {
                journals.receive(Pilot.NYX, at, "bounty_prizes", book.between(4.5e6, 13e6), People.CONCORD,
                        "[r] Nyx Halloran got bounty prizes for killing pirates in " + system);
            }
            for (int kill = 0; kill < KILLS_IN_A_ROOM && day < DAYS_OF_KILLS; kill++) {
                Row pirate = pirate();
                Kills.add(book, Pilot.NYX, at.minusSeconds(60 + book.chance().nextInt(900)), pirate.text(0), 1, system,
                        pirate.number(1) * book.between(0.9, 1.1));
            }
        }
        at = at.plusSeconds(180 + book.chance().nextInt(300));
        if (day < DAYS_OF_PAYMENTS) {
            long agent = agents.get((int) (Math.pow(book.between(0, 1), 2.2) * agents.size()));
            double reward = book.between(1.4e6, 4.6e6);
            journals.receive(Pilot.NYX, at, "agent_mission_reward", reward, agent, "Mission reward");
            journals.receive(Pilot.NYX, at.plusSeconds(1), "agent_mission_time_bonus_reward",
                    reward * book.between(0.7, 1.05), agent, "Mission time bonus reward");
        }
        navy.change(3_600 + book.chance().nextInt(5_200), at.plusSeconds(1200));
        return at;
    }

    private Row pirate() {
        double left = book.between(0, allPirates);
        for (Row pirate : pirates) {
            left -= pirate.number(2);
            if (left <= 0) {
                return pirate;
            }
        }
        return pirates.getFirst();
    }
}
