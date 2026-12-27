package com.evefarm.service;

import com.evefarm.model.StructureRig;
import com.evefarm.service.IndustryCalculator.Structure;
import com.evefarm.util.Bundled;
import com.evefarm.util.Json;
import com.fasterxml.jackson.core.type.TypeReference;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class StructureRigs {

    private static final String RESOURCE = "/industry/structure-rigs.json";
    private static final List<StructureRig> ALL = List.copyOf(Json.read(Bundled.text(RESOURCE),
            new TypeReference<List<StructureRig>>() {
            }, "the structure rigs"));
    private static final Map<Integer, StructureRig> BY_ID = ALL.stream()
            .collect(Collectors.toUnmodifiableMap(StructureRig::typeId, Function.identity()));

    public static Optional<StructureRig> byId(int typeId) {
        return Optional.ofNullable(BY_ID.get(typeId));
    }

    public static List<StructureRig> fitting(Structure structure) {
        return ALL.stream()
                .filter(structure::fits)
                .sorted(Comparator.comparing(StructureRig::label, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public static List<StructureRig> parse(String text, Structure structure) {
        List<StructureRig> rigs = new ArrayList<>();
        for (String part : text == null ? new String[0] : text.split(",")) {
            String id = part.strip();
            if (id.matches("\\d{1,9}")) {
                byId(Integer.parseInt(id)).filter(structure::fits).ifPresent(rigs::add);
            }
        }
        return List.copyOf(rigs);
    }

    public static String format(List<StructureRig> rigs) {
        return rigs.stream().map(rig -> String.valueOf(rig.typeId())).collect(Collectors.joining(","));
    }

    private StructureRigs() {
    }
}
