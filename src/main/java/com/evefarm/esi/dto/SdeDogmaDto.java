package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SdeDogmaDto(
        @JsonProperty("typeID") int typeId,
        @JsonProperty("dogmaAttributes") List<Attribute> attributes
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Attribute(@JsonProperty("attributeID") int id, @JsonProperty("value") double value) {
    }

    public boolean has(int attributeId) {
        return attributes != null && attributes.stream().anyMatch(attribute -> attribute.id() == attributeId);
    }

    public Map<Integer, Double> values() {
        return attributes == null ? Map.of() : attributes.stream()
                .collect(Collectors.toMap(Attribute::id, Attribute::value, (first, again) -> first));
    }
}
