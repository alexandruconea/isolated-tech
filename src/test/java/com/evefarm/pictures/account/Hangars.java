package com.evefarm.pictures.account;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Hangars {

    private static final String THINGS = """
            NYX    | MOTSU    | Golem "Slow Thunder" > 4 Torpedo Launcher II, Bastion Module I, \
            Pith X-Type X-Large Shield Booster, 4 Caldari Navy Ballistic Control System, Large Micro Jump Drive, \
            Gist X-Type 500MN Microwarpdrive, 2 Republic Fleet Target Painter, 9000 Caldari Navy Scourge Torpedo
            NYX    | MOTSU    | Raven Navy Issue "Paper Lantern" > 6 Cruise Missile Launcher II, \
            4 Caldari Navy Ballistic Control System, 2 Pithum A-Type Multispectrum Shield Hardener
            NYX    | MOTSU    | Noctis "Broom" > 4 Salvager II, 4 Small Tractor Beam II
            NYX    | MOTSU    | Tengu "Night Heron" > 12000 Caldari Navy Scourge Heavy Missile
            NYX    | MOTSU    | Buzzard >
            NYX    | MOTSU    | 26000 Caldari Navy Scourge Cruise Missile, 18000 Caldari Navy Inferno Cruise Missile, \
            14000 Caldari Navy Mjolnir Cruise Missile, 7000 Caldari Navy Nova Torpedo, 30 Hammerhead II, \
            40 Hobgoblin II, 300 Cap Booster 800, 1800 Nanite Repair Paste, 6 Agency 'Pyrolancea' DB5 Dose II, \
            2 Standard Cerebral Accelerator
            NYX    | JITA     | 2 Caldari Navy Medium Shield Booster, 5 Caldari Navy Light Missile Launcher, \
            3 Caldari Navy Heavy Assault Missile Launcher, 25000 Caldari Navy Mjolnir Heavy Assault Missile, \
            Zainou 'Deadeye' Missile Bombardment MB-704, Zainou 'Snapshot' Cruise Missiles CM-604, \
            Mid-grade Crystal Omega
            KESSA  | JITA     | Crane "Quick Errand" >
            KESSA  | JITA     | 3 Large Skill Injector, 4 Skill Extractor, 7 Gila, 4 Ishtar, 9 Jackdaw, \
            6 Vexor Navy Issue, 240 Damage Control II, 3400 Hobgoblin II, 9400 Nanite Repair Paste, \
            180 Multispectrum Shield Hardener II, 160 Drone Damage Amplifier II, 120 50MN Microwarpdrive II, \
            210 Large Shield Extender II, 2600 Robotics, 18400 Megacyte, 42000 Zydrine, 96000 Nocxium, \
            31000 Strontium Clathrates, 64000 Compressed Scordite
            KESSA  | AMARR    | Rhea "Long Way Round" > 142000 Nitrogen Isotopes
            KESSA  | AMARR    | 85 Heavy Assault Missile Launcher II, 130 Ballistic Control System II, \
            160 Warp Scrambler II, 2 Gila, 3 Imperial Navy Multispectrum Energized Membrane, \
            6 Republic Fleet Large Shield Extender, 44 Medium Micro Jump Drive
            KESSA  | DODIXIE  | 2 Ishtar, 90 Drone Damage Amplifier II, 3 Vexor Navy Issue, 20 Federation Navy Ogre, \
            1400 Hobgoblin II
            DMITRI | YARD     | Charon "Harbor Mule" >
            DMITRI | YARD     | Orca "Tin Whale" >
            DMITRI | YARD     | 38400000 Tritanium, 9200000 Pyerite, 2150000 Mexallon, 486000 Isogen, 131000 Nocxium, \
            38000 Zydrine, 16200 Megacyte, 8600 Morphite, 412000 Sylramic Fibers, 286000 Fullerides, \
            964000 Crystalline Carbonide, 1900 Fermionic Condensates, 8200 Ferrogel, 4100 Hypersynaptic Fibers, \
            31000 Phenolic Composites, 52000 Nanotransistors, 640000 Titanium Carbide, 420000 Fernite Carbide, \
            515000 Tungsten Carbide, 8400 Robotics, 22000 Mechanical Parts, 18200 Nitrogen Fuel Block, \
            9600 Oxygen Fuel Block, 340 Datacore - Mechanical Engineering, \
            260 Datacore - Minmatar Starship Engineering, 14 Attainment Decryptor, 40 Rifter, 14 Jaguar, 11 Wolf, \
            180 Damage Control II, 2600 Hobgoblin II, 80000 Nova Cruise Missile, 620 R.A.M.- Starship Tech, \
            540 R.A.M.- Robotics
            SABLE  | REFINERY | Hulk "Copper Finch" > 2 Modulated Strip Miner II, 2 Mining Laser Upgrade II
            SABLE  | REFINERY | Mackinaw "Slow Finch" >
            SABLE  | REFINERY | Porpoise "Little Whale" >
            SABLE  | REFINERY | 184000 Compressed Scordite, 96000 Compressed Pyroxeres, 41000 Compressed Kernite, \
            28000 Compressed Omber, 122000 Compressed Plagioclase, 860 Compressed Blue Ice, \
            10 'Augmented' Mining Drone, 3900 Robotics, 6200 Enriched Uranium, 5400 Water-Cooled CPU, 4800 Transmitter
            TOVAN  | OSMON    | Gila "Second Dawn" > 4 Rapid Light Missile Launcher II, 2 Large Shield Extender II, \
            Gistum C-Type Multispectrum Shield Hardener, 3 Drone Damage Amplifier II, \
            8000 Caldari Navy Scourge Light Missile
            TOVAN  | OSMON    | Ikitursa "Low Tide" >
            TOVAN  | OSMON    | Astero "Lamplight" > Covert Ops Cloaking Device II, Sisters Core Probe Launcher
            TOVAN  | OSMON    | Stratios "Kite" >
            TOVAN  | OSMON    | 9 Raging Dark Filament, 7 Raging Exotic Filament, 18 Fierce Dark Filament, \
            6 'Augmented' Hammerhead, 12 Federation Navy Hammerhead, 900 Nanite Repair Paste
            TOVAN  | JITA     | 184 Triglavian Survey Database, 2650 Zero-Point Condensate, \
            3100 Crystalline Isogen-10, 2 Unstable Large Shield Booster Mutaplasmid, \
            4 Decayed 50MN Microwarpdrive Mutaplasmid, Gravid Damage Control Mutaplasmid, Mid-grade Asklepian Alpha
            """;
    private static final String ASSETS = """
            asset_current (character_id, item_id, type_id, quantity, location_id, location_flag, is_singleton, name,
            unit_price, total_value, fetched_at, container_name)""";
    private static final Pattern OPENED = Pattern.compile("(.+?)(?: \"(.+)\")? > ?(.*)");
    private static final long FIRST_ITEM = 1_040_000_000_000L;
    private static final int MONTHS_KEPT = 5;

    private final Book book;
    private long item = FIRST_ITEM;

    private Hangars(Book book) {
        this.book = book;
    }

    static void write(Book book) {
        for (Place place : Place.values()) {
            place.write(book);
        }
        Hangars hangars = new Hangars(book);
        Row.of(THINGS).forEach(hangars::fill);
        for (int month = 1; month <= MONTHS_KEPT; month++) {
            String past = book.day(0).minusMonths(month).toString().substring(0, 7);
            book.change("""
                    INSERT INTO asset_archive (character_id, month, captured_at, item_id, type_id, quantity,
                    location_id, location_flag, is_singleton, name, container_name, unit_price, total_value,
                    is_blueprint_copy) SELECT character_id, ?, ?, item_id, type_id, quantity, location_id,
                    location_flag, is_singleton, name, container_name, unit_price, total_value, is_blueprint_copy
                    FROM asset_current WHERE id % 11 >= ?""", past, past + "-28T10:00:00Z", month);
        }
    }

    private void fill(Row row) {
        Matcher opened = OPENED.matcher(row.text(2));
        if (!opened.matches()) {
            for (Stack stack : Stack.of(row.text(2))) {
                add(row, stack, "Hangar", false, null, null);
            }
            return;
        }
        String name = opened.group(2);
        add(row, new Stack(1, opened.group(1)), "Hangar", true, name, null);
        int slot = 0;
        for (Stack fitted : opened.group(3).isEmpty() ? List.<Stack>of() : Stack.of(opened.group(3))) {
            add(row, fitted, book.any("HiSlot", "MedSlot", "LoSlot") + slot++ % 6, fitted.quantity() == 1, null,
                    name == null ? opened.group(1) : name);
        }
    }

    private void add(Row row, Stack stack, String flag, boolean alone, String name, String inside) {
        double price = book.price(stack.item());
        book.add(ASSETS, row.pilot(0), item++, book.type(stack.item()), stack.quantity(), row.place(1), flag, alone,
                name, price, Book.cents(price * stack.quantity()), book.now(), inside);
    }
}
