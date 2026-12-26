package com.evefarm.service;

import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreMaterial;
import com.evefarm.util.TypedNumber;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record OrePile(List<Stack> stacks, Map<Integer, Long> materials, List<String> unknown) {

    public enum Form {
        RAW, COMPRESSED, BATCH
    }

    public record Stack(Ore ore, Form form, long units) {

        public int typeId() {
            return switch (form) {
                case RAW -> ore.typeId();
                case COMPRESSED -> ore.compressedTypeId();
                case BATCH -> ore.batchTypeId();
            };
        }

        public String name() {
            return switch (form) {
                case RAW -> ore.name();
                case COMPRESSED -> COMPRESSED + ore.name();
                case BATCH -> BATCH_COMPRESSED + ore.name();
            };
        }

        public double volume() {
            return units * switch (form) {
                case RAW -> ore.volume();
                case COMPRESSED -> ore.compressedVolume();
                case BATCH -> ore.batchVolume();
            };
        }

        public long rawUnits() {
            return form == Form.BATCH ? units * OreValues.BATCH_UNITS : units;
        }
    }

    private static final String COMPRESSED = "Compressed ";
    private static final String BATCH_COMPRESSED = "Batch Compressed ";
    private static final String AMOUNT = "([\\d.,'\\u00a0\\u202f ]*\\d[.,]?\\s?[kKmMbB]?)";
    private static final Pattern VOLUME_FIRST =
            Pattern.compile("^" + AMOUNT + "\\s*m(?:3|\\u00b3)\\s+(?:of\\s+)?(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern VOLUME_LAST =
            Pattern.compile("^(.+?)[\\s:]+" + AMOUNT + "\\s*m(?:3|\\u00b3)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNITS_FIRST = Pattern.compile("^" + AMOUNT + "\\s*[x*]?\\s+(.+)$");
    private static final Pattern UNITS_LAST = Pattern.compile("^(.+?)(?:\\s*[x*:]\\s*|\\s+)" + AMOUNT + "$");
    private static final Pattern SPACES = Pattern.compile(" {2,}");
    private static final Pattern VOLUME_CELL = Pattern.compile("^" + AMOUNT + "\\s*m(?:3|\\u00b3)$");

    private record Named(Ore ore, Form form, OreMaterial material) {
    }

    private record Line(String name, double amount, boolean cubicMetres) {
    }

    static Map<Integer, Stack> oneOfEach(OreCatalog catalog) {
        Map<Integer, Stack> stacks = new HashMap<>();
        for (Ore ore : catalog.ores().values()) {
            if (ore.name() != null) {
                stacks.put(ore.typeId(), new Stack(ore, Form.RAW, 1));
                if (ore.compressedTypeId() != null) {
                    stacks.put(ore.compressedTypeId(), new Stack(ore, Form.COMPRESSED, 1));
                }
                if (ore.batchTypeId() != null) {
                    stacks.put(ore.batchTypeId(), new Stack(ore, Form.BATCH, 1));
                }
            }
        }
        return stacks;
    }

    public static OrePile parse(String text, OreCatalog catalog) {
        Map<String, Named> names = names(catalog);
        Map<Integer, Stack> stacks = new LinkedHashMap<>();
        Map<Integer, Long> materials = new LinkedHashMap<>();
        List<String> unknown = new ArrayList<>();
        for (String raw : (text == null ? "" : text).split("\\R")) {
            String line = SPACES.matcher(raw.strip()).replaceAll(" ");
            if (line.isEmpty()) {
                continue;
            }
            Line read = read(line, names);
            Named named = read == null ? null : names.get(key(read.name()));
            if (named == null) {
                unknown.add(line.contains("\t") ? line.substring(0, line.indexOf('\t')).strip() : line);
                continue;
            }
            if (named.material() != null) {
                double each = named.material().volume();
                long units = units(read, each);
                if (units > 0) {
                    materials.merge(named.material().typeId(), units, Long::sum);
                }
                continue;
            }
            Stack one = new Stack(named.ore(), named.form(), 1);
            long units = units(read, one.volume());
            if (units > 0) {
                stacks.merge(one.typeId(), new Stack(one.ore(), one.form(), units),
                        (a, b) -> new Stack(a.ore(), a.form(), a.units() + b.units()));
            }
        }
        return new OrePile(List.copyOf(stacks.values()), materials, unknown);
    }

    private static long units(Line line, double volume) {
        double units = line.cubicMetres() ? volume <= 0 ? 0 : line.amount() / volume : line.amount();
        return (long) Math.floor(units + 1e-6);
    }

    private static Line read(String line, Map<String, Named> names) {
        if (line.contains("\t")) {
            return readCells(line.split("\t"));
        }
        if (names.containsKey(key(line))) {
            return new Line(line, 1, false);
        }
        Line read = read(VOLUME_FIRST.matcher(line), 1, 2, true, names);
        if (read == null) {
            read = read(VOLUME_LAST.matcher(line), 2, 1, true, names);
        }
        if (read == null) {
            read = read(UNITS_FIRST.matcher(line), 1, 2, false, names);
        }
        return read != null ? read : read(UNITS_LAST.matcher(line), 2, 1, false, names);
    }

    private static Line read(Matcher matcher, int amountGroup, int nameGroup, boolean cubicMetres,
                             Map<String, Named> names) {
        if (!matcher.matches() || !names.containsKey(key(matcher.group(nameGroup)))) {
            return null;
        }
        Double amount = TypedNumber.amount(matcher.group(amountGroup).replace("'", ""));
        return amount == null || amount < 0 ? null : new Line(matcher.group(nameGroup), amount, cubicMetres);
    }

    private static Line readCells(String[] cells) {
        String name = cells[0].strip();
        for (int i = 1; i < cells.length; i++) {
            Double amount = TypedNumber.amount(cells[i].replace("'", ""));
            if (amount != null && amount >= 0) {
                return new Line(name, amount, false);
            }
        }
        for (int i = 1; i < cells.length; i++) {
            Matcher volume = VOLUME_CELL.matcher(cells[i].strip());
            Double amount = volume.matches() ? TypedNumber.amount(volume.group(1).replace("'", "")) : null;
            if (amount != null) {
                return new Line(name, amount, true);
            }
        }
        return new Line(name, 1, false);
    }

    private static Map<String, Named> names(OreCatalog catalog) {
        Map<String, Named> names = new HashMap<>();
        for (Ore ore : catalog.ores().values()) {
            if (ore.name() != null) {
                String oldName = OreFacts.oldName(ore.typeId());
                if (!oldName.isEmpty()) {
                    name(names, ore, oldName);
                }
            }
        }
        for (Ore ore : catalog.ores().values()) {
            if (ore.name() != null) {
                name(names, ore, ore.name());
            }
        }
        catalog.materials().values().forEach(material ->
                names.put(key(material.name()), new Named(null, null, material)));
        return names;
    }

    private static void name(Map<String, Named> names, Ore ore, String name) {
        names.put(key(name), new Named(ore, Form.RAW, null));
        if (ore.compressedTypeId() != null) {
            names.put(key(COMPRESSED + name), new Named(ore, Form.COMPRESSED, null));
        }
        if (ore.batchTypeId() != null) {
            names.put(key(BATCH_COMPRESSED + name), new Named(ore, Form.BATCH, null));
        }
    }

    private static String key(String name) {
        String key = name.strip().toLowerCase(Locale.ROOT);
        return key.endsWith("*") ? key.substring(0, key.length() - 1).strip() : key;
    }
}
