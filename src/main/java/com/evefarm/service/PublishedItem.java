package com.evefarm.service;

import com.evefarm.esi.SdeApi;
import com.evefarm.esi.dto.SdeGroupDto;
import com.evefarm.esi.dto.SdeTypeDto;
import com.evefarm.util.Parallel;

import java.util.List;
import java.util.Map;
import java.util.Optional;

record PublishedItem(SdeTypeDto type, SdeGroupDto group, Map<Integer, Double> attributes) {

    private static final int PARALLEL_REQUESTS = 8;

    static List<PublishedItem> among(Map<Integer, Map<Integer, Double>> attributesByType, SdeApi sde) {
        List<SdeTypeDto> types = Parallel.map(attributesByType.keySet(), PARALLEL_REQUESTS, sde::type).stream()
                .flatMap(Optional::stream).filter(SdeTypeDto::published).toList();
        Map<Integer, Optional<SdeGroupDto>> groups = Parallel.byItem(
                types.stream().map(SdeTypeDto::groupId).toList(), PARALLEL_REQUESTS, sde::group);
        return types.stream().flatMap(type -> groups.get(type.groupId()).stream()
                .map(group -> new PublishedItem(type, group, attributesByType.get(type.typeId())))).toList();
    }

    int typeId() {
        return type.typeId();
    }

    String name() {
        return type.name();
    }

    double attribute(int attributeId, double otherwise) {
        return attributes.getOrDefault(attributeId, otherwise);
    }

    int whole(int attributeId, double otherwise) {
        return (int) Math.round(attribute(attributeId, otherwise));
    }
}
