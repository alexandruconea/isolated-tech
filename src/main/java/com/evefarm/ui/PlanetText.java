package com.evefarm.ui;

import com.evefarm.model.PlanetType;
import com.evefarm.service.PlanetChains;
import com.evefarm.util.Text;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

final class PlanetText {

    private static final double WHOLE_FROM = 100;

    static String units(double units) {
        return units >= WHOLE_FROM ? Text.count(Math.round(units)) : OreValuesTableModel.number(units);
    }

    static String counted(long count, String one, String many) {
        return Text.count(count) + " " + (count == 1 ? one : many);
    }

    static String colonies(long count) {
        return counted(count, "colony", "colonies");
    }

    static String characters(long count) {
        return counted(count, "character", "characters");
    }

    static String jumps(long count) {
        return counted(count, "jump", "jumps");
    }

    static String days(double days) {
        return counted(Math.max(1, (long) Math.ceil(days)), "day", "days");
    }

    static String names(PlanetChains chains, Collection<Integer> typeIds) {
        return typeIds.stream().map(chains::name).sorted().collect(Collectors.joining(", "));
    }

    static String types(List<PlanetType> types) {
        return types.stream().map(PlanetType::toString).collect(Collectors.joining(", "));
    }

    private PlanetText() {
    }
}
