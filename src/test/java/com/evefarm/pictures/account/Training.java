package com.evefarm.pictures.account;

import com.evefarm.pictures.PublicFiles;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

final class Training {

    private static final Map<Pilot, Set<String>> TRADES = Map.of(
            Pilot.NYX, Set.of("Missiles", "Shields", "Targeting", "Social"),
            Pilot.KESSA, Set.of("Trade", "Spaceship Command", "Navigation"),
            Pilot.DMITRI, Set.of("Production", "Science", "Resource Processing"),
            Pilot.SABLE, Set.of("Resource Processing", "Planet Management", "Production"),
            Pilot.TOVAN, Set.of("Drones", "Shields", "Scanning"));
    private static final String PLANETS = "Command Center Upgrades, Interplanetary Consolidation, Planetology, "
            + "Advanced Planetology, Remote Sensing";
    private static final String LEVELS = """
            NYX, KESSA, DMITRI, SABLE, TOVAN | 5 | Accounting, Broker Relations, Trade, Cybernetics, Industry, Science
            NYX, KESSA, DMITRI, SABLE, TOVAN | 4 | PLANETS, Biology, Connections, Drones, Energy Grid Upgrades, \
            Infomorph Psychology, Reprocessing, Shield Management, Social, Weapon Upgrades
            NYX    | 5 | Command Center Upgrades, Interplanetary Consolidation
            NYX    | 4 | Caldari Battleship, Cruise Missile Specialization, Advanced Weapon Upgrades, \
            Guided Missile Precision, Warhead Upgrades, Rapid Launch, Infomorph Synchronizing, Missile Projection, \
            Tactical Shield Manipulation
            NYX    | 3 | Marauders, Torpedo Specialization
            KESSA  | 5 | Jump Drive Calibration, Jump Fuel Conservation, Jump Drive Operation, Caldari Freighter, \
            Transport Ships
            KESSA  | 4 | Jump Freighters
            DMITRI | 5 | Advanced Industry, Mass Production, Laboratory Operation, Reactions, \
            Mechanical Engineering, Minmatar Starship Engineering, Minmatar Encryption Methods, \
            Advanced Small Ship Construction
            DMITRI | 4 | Mass Reactions, Advanced Mass Production, Advanced Laboratory Operation
            SABLE  | 5 | Mining Barge, Exhumers, Astrogeology, Mining, Mining Upgrades, PLANETS
            TOVAN  | 5 | Gallente Cruiser, Caldari Cruiser, Drones, Drone Interfacing, Shield Management
            """;
    private static final String PLAN = """
            Caldari Battleship            | 5 | needed  |
            Marauders                     | 4 | planned |
            Cruise Missile Specialization | 5 | planned |
            Torpedo Specialization        | 4 | planned |
            Advanced Weapon Upgrades      | 5 | planned |
            Guided Missile Precision      | 5 | planned |
            Warhead Upgrades              | 5 | planned |
            Rapid Launch                  | 5 | planned |
            Marauders                     | 5 | planned | after the remap
            Infomorph Synchronizing       | 5 | planned |
            Missile Projection            | 5 | planned |
            Tactical Shield Manipulation  | 5 | planned |
            """;
    private static final String MINDS = """
            NYX    | 17 | 21 | 21 | 32 | 26 | 184000 | 2 | MOTSU | 0.45
            KESSA  | 22 | 21 | 21 | 21 | 21 | 0      | 1 | JITA  | 6.2
            DMITRI | 17 | 32 | 26 | 21 | 21 | 0      | 1 | MOTSU | 1.6
            SABLE  | 17 | 32 | 26 | 21 | 21 | 0      | 1 | MOTSU | 12
            TOVAN  | 17 | 21 | 21 | 32 | 26 | 0      | 1 | OSMON | 2.1
            """;
    private static final int IMPLANT_SLOT = 331;
    private static final String LEARNING = "Ocular Filter - Improved, Memory Augmentation - Improved, "
            + "Neural Boost - Improved, Cybernetic Subprocessor - Improved, Social Adaptation Chip - Improved";
    private static final String CLONES = """
            NYX    |       |          | LEARNING, Zainou 'Snapshot' Cruise Missiles CM-604
            NYX    | JITA  | Training | LEARNING
            NYX    | OSMON | Travel   |
            NYX    | MOTSU |          | Mid-grade Crystal Alpha, Mid-grade Crystal Beta, Mid-grade Crystal Gamma, \
            Mid-grade Crystal Delta, Mid-grade Crystal Epsilon, Mid-grade Crystal Omega, \
            Zainou 'Deadeye' Missile Bombardment MB-704, Zainou 'Snapshot' Cruise Missiles CM-604
            KESSA  |       |          | Memory Augmentation - Improved, Social Adaptation Chip - Improved
            KESSA  | AMARR | Hauler   |
            KESSA  | JITA  |          | Neural Boost - Standard, Social Adaptation Chip - Improved
            DMITRI |       |          | LEARNING, Zainou 'Beancounter' Industry BX-804
            DMITRI | JITA  | Market   |
            DMITRI | MOTSU |          | LEARNING, Zainou 'Beancounter' Industry BX-804
            SABLE  |       |          | Memory Augmentation - Improved, Cybernetic Subprocessor - Improved, \
            Zainou 'Beancounter' Reprocessing RX-804
            SABLE  | JITA  |          | Memory Augmentation - Improved, Neural Boost - Improved, \
            Inherent Implants 'Highwall' Mining MX-1003
            SABLE  | MOTSU | Spare    |
            TOVAN  |       |          | Mid-grade Asklepian Alpha, Mid-grade Asklepian Beta, \
            Mid-grade Asklepian Gamma, Mid-grade Asklepian Delta
            TOVAN  | JITA  | Training | LEARNING
            TOVAN  | MOTSU | PvP      | Mid-grade Asklepian Alpha, Mid-grade Asklepian Beta, Mid-grade Asklepian Gamma
            """;

    private record Skill(int id, String name, String group, int rank) {

        private long points(int level) {
            return (long) Math.ceil(250 * rank * Math.pow(32, (level - 1) / 2.0));
        }
    }

    static void write(Book book, PublicFiles files) {
        List<Skill> skills = book.read("SELECT type_id, name, group_name, skill_rank FROM sde_skill ORDER BY type_id",
                row -> new Skill(row.getInt(1), row.getString(2), row.getString(3), row.getInt(4)));
        Map<Pilot, String> implants = clones(book, files);
        for (Row mind : Row.of(MINDS)) {
            Pilot pilot = mind.pilot(0);
            Map<String, Integer> levels = levels(book, pilot, skills);
            long total = 0;
            for (Skill skill : skills) {
                int level = levels.get(skill.name());
                if (level > 0) {
                    total += skill.points(level);
                    book.add("character_skill (character_id, skill_id, skillpoints, trained_level, active_level)",
                            pilot, skill.id(), skill.points(level), level, level);
                }
            }
            book.add("""
                    character_attributes (character_id, charisma, intelligence, memory, perception, willpower,
                    unallocated_sp, bonus_remaps, implant_ids, total_sp, last_remap_date, remap_cooldown_date,
                    fetched_at)""",
                    pilot, mind.whole(1), mind.whole(2), mind.whole(3), mind.whole(4), mind.whole(5), mind.whole(6),
                    mind.whole(7), implants.get(pilot), total, book.ago(210), book.ago(30 * pilot.ordinal() - 155),
                    book.now());
            book.add("character_clones (character_id, home_location_id, last_clone_jump_date, updated_at)", pilot,
                    mind.place(8), book.ago(mind.number(9)), book.now());
        }
        plans(book, skills.stream().collect(Collectors.toMap(Skill::name, Skill::id)));
    }

    private static Map<String, Integer> levels(Book book, Pilot pilot, List<Skill> skills) {
        Map<String, Integer> levels = new HashMap<>();
        for (Skill skill : skills) {
            levels.put(skill.name(), TRADES.get(pilot).contains(skill.group()) ? 3 + book.chance().nextInt(3)
                    : book.happens(0.6) ? 0 : 1 + book.chance().nextInt(4));
        }
        for (Row row : Row.of(LEVELS)) {
            if (List.of(row.text(0).split(", ")).contains(pilot.name())) {
                for (String skill : row.text(2).replace("PLANETS", PLANETS).split(", ")) {
                    levels.put(skill, row.whole(1));
                }
            }
        }
        if (pilot == Pilot.KESSA) {
            book.read("""
                    SELECT name, MAX(4, level) FROM sde_jump_ship_skill JOIN sde_skill
                    ON sde_skill.type_id = skill_id WHERE sde_jump_ship_skill.type_id = ?""",
                    row -> levels.merge(row.getString(1), row.getInt(2), Math::max), book.type("Rhea"));
        }
        return levels;
    }

    private static Map<Pilot, String> clones(Book book, PublicFiles files) {
        Map<Pilot, String> implantsNow = new HashMap<>();
        Set<Integer> known = new TreeSet<>();
        List<Row> clones = Row.of(CLONES);
        for (int i = 0; i < clones.size(); i++) {
            Row clone = clones.get(i);
            List<Integer> types = clone.textOrNull(3) == null ? List.of()
                    : Stack.of(clone.text(3).replace("LEARNING", LEARNING)).stream()
                            .map(implant -> book.type(implant.item())).toList();
            known.addAll(types);
            String implants = types.stream().map(String::valueOf).collect(Collectors.joining(","));
            boolean inUse = clone.textOrNull(1) == null;
            if (inUse) {
                implantsNow.put(clone.pilot(0), implants);
            }
            book.add("character_clone (character_id, jump_clone_id, location_id, name, implants)", clone.pilot(0),
                    inUse ? 0 : i, inUse ? null : clone.place(1), clone.textOrNull(2), implants);
        }
        known.forEach(implant -> slot(book, files, implant));
        return implantsNow;
    }

    private static void slot(Book book, PublicFiles files, int implant) {
        for (JsonNode attribute : files.type(implant).path("dogma_attributes")) {
            if (attribute.path("attribute_id").asInt() == IMPLANT_SLOT) {
                book.add("implant_slot (type_id, slot)", implant, attribute.path("value").asInt());
            }
        }
    }

    private static void plans(Book book, Map<String, Integer> skills) {
        String plans = "skill_plan (plan_id, character_id, name, created_at)";
        book.add(plans, 1, Pilot.NYX, "Caldari Marauder", book.ago(40));
        book.add(plans, 2, Pilot.NYX, "Command ships", book.ago(12));
        book.add(plans, 3, Pilot.NYX, "Mining Barge V", book.ago(5));
        List<Row> steps = Row.of(PLAN);
        for (int i = 0; i < steps.size(); i++) {
            Row step = steps.get(i);
            book.add("skill_plan_entry (plan_id, position, skill_id, level, planned, notes)", 1, i,
                    skills.get(step.text(0)), step.whole(1), step.text(2).equals("planned"), step.textOrNull(3));
        }
    }

    private Training() {
    }
}
