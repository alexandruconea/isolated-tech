package com.evefarm.ui;

import com.evefarm.model.Ore;
import com.evefarm.model.OreKind;
import com.evefarm.service.OreFacts;
import com.evefarm.service.OreValues.Sale;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

final class OreValuesTableModel extends ColumnTableModel<OreValueLine> {

    static final String ORE = "ore";
    static final String REFINED = "refined";
    static final String REFINES_INTO = "refinesInto";
    private static final Map<Integer, String> MINERALS = named(34, "Tritanium", 35, "Pyerite", 36, "Mexallon",
            37, "Isogen", 38, "Nocxium", 39, "Zydrine", 40, "Megacyte", 11399, "Morphite");
    private static final Map<Integer, String> ICE_PRODUCTS = named(16274, "Helium", 17889, "Hydrogen",
            17888, "Nitrogen", 17887, "Oxygen", 16272, "Heavy Water", 16273, "Liquid Ozone", 16275, "Strontium");
    private static final Map<Integer, String> MOON_MATERIALS = named(16633, "Hydrocarbons",
            16634, "Atmospheric Gases", 16635, "Evaporite Deposits", 16636, "Silicates", 16637, "Tungsten",
            16638, "Titanium", 16639, "Scandium", 16640, "Cobalt", 16641, "Chromium", 16642, "Vanadium",
            16643, "Cadmium", 16644, "Platinum", 16646, "Mercury", 16647, "Caesium", 16648, "Hafnium",
            16649, "Technetium", 16650, "Dysprosium", 16651, "Neodymium", 16652, "Promethium", 16653, "Thulium");

    OreValuesTableModel(OreKind kind) {
        super(columns(kind));
    }

    private static Map<Integer, String> named(Object... idsAndNames) {
        Map<Integer, String> names = new LinkedHashMap<>();
        for (int i = 0; i < idsAndNames.length; i += 2) {
            names.put((Integer) idsAndNames[i], (String) idsAndNames[i + 1]);
        }
        return names;
    }

    static Map<Integer, String> materials(OreKind kind) {
        return switch (kind) {
            case ORE -> MINERALS;
            case ICE -> ICE_PRODUCTS;
            case MOON -> MOON_MATERIALS;
            case GAS -> Map.of();
        };
    }

    private static List<ColumnDef<OreValueLine>> columns(OreKind kind) {
        boolean gas = kind == OreKind.GAS;
        List<ColumnDef<OreValueLine>> columns = new ArrayList<>();
        columns.add(new ColumnDef<>(ORE, kind.toString(), EveEntity.class,
                line -> EveEntity.item(line.row().ore().name(), line.row().ore().typeId()),
                "Double-click to see its price history"));
        columns.add(new ColumnDef<>("oldName", "Old Name", String.class, false,
                line -> OreFacts.oldName(line.row().ore().typeId()),
                "What it was called before the names became grades"));
        if (kind == OreKind.MOON) {
            columns.add(new ColumnDef<>("rarity", "Rarity", String.class, line -> line.row().ore().moonRarity(),
                    "How rare the moon is, from R4, the most common, to R64"));
        }
        columns.add(new ColumnDef<>("unitVolume", "Volume", String.class, false,
                line -> number(line.row().ore().volume()) + " m3", "The volume of one unit, in m3"));
        columns.add(new ColumnDef<>("units", "Units", Count.class, false,
                line -> new Count((long) line.row().units()), "How many units the amount above is"));
        boolean moon = kind == OreKind.MOON;
        materials(kind).forEach((typeId, name) -> columns.add(new ColumnDef<>("material" + typeId, name, Count.class,
                !moon, line -> amount(line, typeId), "How much " + name + " the amount above refines into")));
        if (!gas) {
            columns.add(new ColumnDef<>(REFINES_INTO, "Refines Into", String.class, moon,
                    line -> MiningTableModel.refinedInto(line.materials()),
                    "What the amount above refines into, at your refining yield"));
            columns.add(new ColumnDef<>("yield", "Yield", String.class, false,
                    line -> percent(line.row().refiningYield()), "Your refining yield for it"));
            columns.add(new ColumnDef<>(REFINED, "Refined", Isk.class,
                    line -> isk(line.row().refined(), line.highest().refined()),
                    "What you get for the materials, when you refine it. The three highest are green"));
        }
        columns.add(new ColumnDef<>("raw", "Raw", Isk.class, line -> isk(line.row().raw(), line.highest().raw()),
                "What you get when you sell it as it is mined. A gray one has a price that can't be trusted: "
                        + "point at it to see why"));
        columns.add(new ColumnDef<>("compressed", "Compressed", Isk.class,
                line -> isk(line.row().compressed(), line.highest().compressed()),
                "What you get when you compress it and sell it. A gray one has a price that can't be trusted: "
                        + "point at it to see why"));
        if (!gas) {
            columns.add(new ColumnDef<>("batch", "Batch Compressed", Isk.class, false,
                    line -> isk(line.row().batch(), line.highest().batch()),
                    "What its old compressed blocks sell for. They can no longer be made"));
            columns.add(new ColumnDef<>("rawOfRefined", "Raw to Refined", String.class, false,
                    line -> share(line.row().raw(), line.row().refined()),
                    "How much more or less it brings raw than refined"));
            columns.add(new ColumnDef<>("compressedOfRefined", "Compressed to Refined", String.class, false,
                    line -> share(line.row().compressed(), line.row().refined()),
                    "How much more or less it brings compressed than refined"));
        } else {
            columns.add(new ColumnDef<>("decompressed", "Decompressed", Isk.class, false,
                    line -> Isk.of(line.row().decompressed()).withoutCents(),
                    "What is left of the raw value after you compress it and decompress it again elsewhere"));
        }
        columns.add(new ColumnDef<>("iskPerM3", "ISK/m3", Isk.class,
                line -> isk(line.row().perCubicMetre(), line.row().best(), line.highest().best()),
                "What each m3 mined brings, sold the best way"));
        columns.add(new ColumnDef<>("way", "Best Way", String.class,
                line -> line.row().way() == null ? "" : line.row().way().toString(),
                "Which brings more: to refine it and sell the materials, to sell it raw, or to compress it and "
                        + "sell it"));
        columns.add(new ColumnDef<>("iskPerHour", "ISK/h", Isk.class,
                line -> isk(line.row().perHour(), line.row().best(), line.highest().best()).withoutCents(),
                "What an hour of mining brings, at the speed above"));
        columns.add(new ColumnDef<>("soldPerDay", "Sold per Day", String.class,
                line -> line.row().soldPerDay() == null ? "" : TradeHubTableModel.perDay(line.row().soldPerDay()) + " m3",
                "About how much is bought in the region each day, raw and compressed together, over the last 30 days"));
        columns.add(new ColumnDef<>("found", "Found In", OreFound.class, line -> new OreFound(line.row().places()),
                "Where it is found. The letters are the empires it is near: Amarr, Caldari, Gallente and Minmatar"));
        columns.add(new ColumnDef<>("typeId", "Type ID", Integer.class, false, line -> line.row().ore().typeId(),
                "EVE's ID of the ore"));
        return columns;
    }

    private static Count amount(OreValueLine line, int typeId) {
        Double amount = line.row().materials().get(typeId);
        return amount == null ? null : new Count((long) Math.floor(amount));
    }

    static Isk isk(Sale sale, double highlightFrom) {
        if (sale.doubt() != null) {
            return Isk.doubted(sale.value(), sale.doubt()).withoutCents();
        }
        return isk(sale.value(), sale.value(), highlightFrom).withoutCents();
    }

    private static Isk isk(Double shown, Double ranked, double highlightFrom) {
        return ranked != null && ranked > 0 && ranked >= highlightFrom ? Isk.signed(shown) : Isk.of(shown);
    }

    static String share(Sale sale, Sale refined) {
        return !sale.counts() || !refined.counts() || refined.value() <= 0 ? ""
                : change(sale.value() / refined.value() - 1);
    }

    static String change(double share) {
        return String.format(Locale.US, "%+.1f%%", share * 100);
    }

    static String percent(double share) {
        return String.format(Locale.US, "%.1f%%", share * 100);
    }

    static String number(double value) {
        String text = String.format(Locale.US, "%,.2f", value);
        return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
    }

    static String about(Ore ore) {
        String oldName = OreFacts.oldName(ore.typeId());
        return List.of(oldName.isEmpty() ? "" : "It was called " + oldName + ".", OreFacts.note(ore)).stream()
                .filter(text -> !text.isEmpty()).collect(Collectors.joining("\n"));
    }
}
