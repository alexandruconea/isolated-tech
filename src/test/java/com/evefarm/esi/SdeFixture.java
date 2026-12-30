package com.evefarm.esi;

import com.evefarm.esi.dto.SdeGroupDto;
import com.evefarm.esi.dto.SdeTypeDto;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public final class SdeFixture {

    public final SdeApi api = mock(SdeApi.class);
    private final Map<Integer, Map<Integer, Double>> attributes = new HashMap<>();

    public SdeFixture() {
        when(api.attributesOfTypesWith(anyInt())).thenAnswer(call -> {
            Map<Integer, Map<Integer, Double>> found = new HashMap<>(attributes);
            found.values().removeIf(values -> !values.containsKey(call.<Integer>getArgument(0)));
            return found;
        });
    }

    public SdeFixture group(int groupId, String name, int categoryId, boolean published) {
        doReturn(Optional.of(new SdeGroupDto(groupId, name, categoryId, published))).when(api).group(groupId);
        return this;
    }

    public SdeFixture type(int typeId, String name, int groupId, Map<Integer, Double> values) {
        return type(new SdeTypeDto(typeId, name, "", groupId, true, 0), values);
    }

    public SdeFixture type(SdeTypeDto type, Map<Integer, Double> values) {
        doReturn(Optional.of(type)).when(api).type(type.typeId());
        doReturn(values).when(api).attributes(type.typeId());
        attributes.put(type.typeId(), values);
        return this;
    }
}
