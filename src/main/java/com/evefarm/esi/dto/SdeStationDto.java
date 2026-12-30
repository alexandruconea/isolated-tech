package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SdeStationDto(
        @JsonProperty("solarSystemID") long solarSystemId,
        @JsonProperty("typeID") Long typeId
) {
}
