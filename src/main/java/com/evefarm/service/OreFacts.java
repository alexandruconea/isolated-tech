package com.evefarm.service;

import com.evefarm.model.Ore;
import com.evefarm.model.OrePlace;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class OreFacts {

    private static final String RESOURCE = "/mining/ores.json";
    private static final Contents CONTENTS = load();
    private static final Map<Integer, Family> FAMILIES = CONTENTS.families().stream()
            .collect(Collectors.toUnmodifiableMap(Family::groupId, Function.identity()));
    private static final Map<Integer, Type> TYPES = CONTENTS.types().stream()
            .collect(Collectors.toUnmodifiableMap(Type::typeId, Function.identity()));

    private record Family(int groupId, String name, int skillId, List<OrePlace> found, String note) {
    }

    private record Type(int typeId, String name, List<OrePlace> found, String note) {
    }

    private record Contents(List<Family> families, List<Type> types, Map<Integer, Map<Integer, Long>> averages,
                            Map<Integer, String> oldNames, Set<Integer> leftOut) {
    }

    public static List<OrePlace> places(Ore ore) {
        Type type = TYPES.get(ore.typeId());
        if (type != null) {
            return type.found();
        }
        Family family = FAMILIES.get(ore.groupId());
        return family == null ? List.of() : family.found();
    }

    public static String note(Ore ore) {
        Type type = TYPES.get(ore.typeId());
        if (type != null && type.note() != null) {
            return type.note();
        }
        Family family = FAMILIES.get(ore.groupId());
        return family == null || family.note() == null ? "" : family.note();
    }

    public static Integer skill(Ore ore) {
        Family family = FAMILIES.get(ore.groupId());
        return family == null ? null : family.skillId();
    }

    static List<String> familiesRefinedWith(int skillId) {
        return CONTENTS.families().stream().filter(family -> family.skillId() == skillId).map(Family::name).toList();
    }

    public static String oldName(int typeId) {
        return CONTENTS.oldNames().getOrDefault(typeId, "");
    }

    public static Map<Integer, Long> averageMaterials(int typeId) {
        return CONTENTS.averages().getOrDefault(typeId, Map.of());
    }

    public static boolean isLeftOut(int typeId) {
        return CONTENTS.leftOut().contains(typeId);
    }

    private static Contents load() {
        try (InputStream in = OreFacts.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(RESOURCE + " is missing");
            }
            return new ObjectMapper().readValue(in, Contents.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't read what is known about the ores", e);
        }
    }

    private OreFacts() {
    }
}
