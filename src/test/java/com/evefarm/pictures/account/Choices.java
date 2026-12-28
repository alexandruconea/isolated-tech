package com.evefarm.pictures.account;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.util.Json;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Choices {

    private static final String LAYOUTS = """
            assets       | character:165 item:290 group:165 qty:75 fittedTo:110 totalVolume:118 unitPrice:125 \
            totalValue:140
            journal      | character:130 date:135 type:205 amount:115 balance:125 description:200 firstParty:145 \
            secondParty:145
            transactions | character:142 date:135 side:46 item:215 quantity:72 price:118 total:128 client:142 \
            location:175
            marketOrders | character:142 item:235 side:46 status:58 price:118 outbid:62 quantity:120 escrow:122 \
            location:140 expires:135
            contracts    | info:30 character:142 type:112 status:92 title:225 acceptor:145 startLocation:140 \
            price:130 reward:108 issued:135
            lpStore      | item:235 quantity:65 lpCost:68 iskCost:105 otherRequirements:180 sellPrice:115 \
            dailyVolume:92 iskPerLpSell:112 netIskPerLpSell:125 profitSell:122
            lpHoldings   | item:270 remaining:65 bought:65 averageCost:125 breakEven:125 target:125 sellNow:125 \
            ifSoldNow:130 realized:125
            lpLots       | date:135 item:250 units:65 remaining:60 sold:60 lp:80 costPerUnit:120 target:120 \
            iskPerLpNow:90 ifSoldNow:125 notes:140
            abyss        | started:135 tier:115 weather:75 fleet:75 ship:75 time:55 result:75 loot:125 filament:115 \
            profit:125 iskPerHour:120 notes:200
            spawns       | time:135 character:110 system:90 kind:95 killed:60 bounty:110 duration:75 composition:480
            agents       | agent:170 corporation:120 level:50 station:260 system:105 security:70 region:115 \
            division:95 locator:65
            whatToBuild  | product:210 tech:60 owner:165 blueprint:150 me:45 te:45 cost:120 profit:115 margin:70 \
            iskPerHour:110 time:85 soldPerDay:90
            industryJobs | character:180 activity:170 status:75 product:190 runs:55 cost:110 facility:195 \
            startDate:135 endDate:135
            blueprints   | owner:170 blueprint:290 kind:75 me:50 te:50 runs:60 qty:50 group:220 location:230
            skillPlan    | position:34 skill:205 type:86 time:98 finish:126 sp:84 attributes:162 notes:145
            """;
    private static final String WIDTHS = """
            missionAgents   | agent:170 corporation:150 faction:145 missions:80 isk:125 perMission:130
            officers        | time:150 officer:125 class:118 result:52 character:92 system:68 belt:108 escort:88 \
            bounty:138 drops:128 total:128 payout:85
            officerSpawn    | npc:165 spawnClass:78 group:125 kills:48 bounty:105 firstSeen:78 lastKill:78 dealt:82 \
            taken:82
            officerDrops    | item:210 quantity:35 unitPrice:118 total:118
            standingsAgents | character:145 name:145 standing:70 corporation:165 level:50 division:92 system:104
            """;

    static void write(Book book) {
        book.change("DELETE FROM app_settings WHERE key NOT LIKE '%imported_at' AND key <> ?",
                SettingsDao.INDUSTRY_CATALOG_FORMAT);
        book.change("UPDATE app_settings SET value = ? WHERE key LIKE '%imported_at'", book.ago(0.5));
        settings(book).forEach((key, value) -> book.add("app_settings (key, value)", key, value.toString()));
        for (Row layout : Row.of(LAYOUTS)) {
            Map<String, Integer> widths = widths(layout);
            book.add("table_column_state (panel_key, columns_json)", layout.text(0), Json.write(widths.keySet()));
            saveWidths(book, layout.text(0), widths);
        }
        Row.of(WIDTHS).forEach(layout -> saveWidths(book, layout.text(0), widths(layout)));
        for (String read : List.of("ASSETS", "SKILLS")) {
            book.add("update_cooldown (category, last_refreshed_at)", read, book.ago(0.01));
        }
    }

    private static Map<String, Integer> widths(Row layout) {
        Map<String, Integer> widths = new LinkedHashMap<>();
        Arrays.stream(layout.text(1).split(" ")).map(column -> column.split(":"))
                .forEach(column -> widths.put(column[0], Integer.valueOf(column[1])));
        return widths;
    }

    private static void saveWidths(Book book, String table, Map<String, Integer> widths) {
        book.add("table_column_width (table_key, widths_json)", table, Json.write(widths));
    }

    private static Map<String, Object> settings(Book book) {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put(SettingsDao.LAST_RUN_VERSION, "9.9.9");
        settings.put(SettingsDao.UPDATE_AUTO_CHECK, false);
        settings.put(SettingsDao.PRICE_PROVIDER, "fuzzwork");
        settings.put(SettingsDao.VOICE_VOLUME, 60);
        for (String alert : List.of(SettingsDao.ALERT_PLAYER_ATTACK, SettingsDao.ALERT_NPC_ATTACK,
                SettingsDao.ALERT_DECLOAK, SettingsDao.ALERT_DESKTOP, SettingsDao.ALERT_VOICE,
                SettingsDao.ALERT_INTEL)) {
            settings.put(alert, false);
        }
        settings.put(SettingsDao.MAIN_CHARACTER_ID, Pilot.NYX.id());
        settings.put(SettingsDao.INDUSTRY_CHARACTER_ID, Pilot.DMITRI.id());
        settings.put(SettingsDao.SELLING_CHARACTER_ID, Pilot.KESSA.id());
        settings.put(SettingsDao.BELT_KILL_MILESTONE, 900_000_000);
        settings.put(SettingsDao.LP_STORE_FAVORITE_CORPORATION_ID, People.CALDARI_NAVY);
        settings.put(SettingsDao.LP_STORE_TARGET_ISK_PER_LP, 1_000);
        settings.put(SettingsDao.MISSION_REPORT_PERIOD, "WEEK");
        settings.put(SettingsDao.ABYSS_TIER, "CHAOTIC");
        settings.put(SettingsDao.ABYSS_WEATHER, "DARK");
        settings.put(SettingsDao.ABYSS_FLEET, "CRUISER");
        settings.put(SettingsDao.ORE_AMOUNT, 10_000);
        settings.put(SettingsDao.JUMP_SHIP, book.type("Rhea"));
        settings.put(SettingsDao.JUMP_PILOT, Pilot.KESSA.id());
        settings.put(SettingsDao.INDUSTRY_BLUEPRINT, book.blueprintOf("Jaguar"));
        settings.put(SettingsDao.INDUSTRY_SYSTEM, "Perimeter");
        settings.put(SettingsDao.INDUSTRY_STRUCTURE, "AZBEL");
        settings.put(SettingsDao.INDUSTRY_FACILITY_TAX, 1);
        settings.put(SettingsDao.INDUSTRY_RIGS + "AZBEL", "43707,37174,43714");
        settings.put(SettingsDao.STANDINGS_DIVIDER, 585);
        settings.put(SettingsDao.PLANET_PLAN, Json.write(Map.of("placeKind", "SYSTEM", "placeId", book.system("Akora"),
                "jumpsAround", 2, "startFrom", "RAW", "visitDays", 3, "ownersTax", 0.05)));
        settings.put(SettingsDao.FORECAST_VIEWS, Json.write(List.of(
                Map.of("name", "Everyone, 90 days", "characters", "all", "combination", "Net Worth",
                        "horizon", "DAYS_90", "windowDays", 60, "goal", 1.1e11),
                Map.of("name", "Main to the end of the year", "characters", "main", "combination", "Wallet + LP",
                        "horizon", "YEAR_END", "windowDays", 30))));
        settings.put(SettingsDao.FORECAST_VIEW, "Everyone, 90 days");
        return settings;
    }

    private Choices() {
    }
}
