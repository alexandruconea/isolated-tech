package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PlanetDto(
        @JsonProperty("planet_id") long planetId,
        @JsonProperty("solar_system_id") long solarSystemId,
        @JsonProperty("planet_type") String planetType,
        @JsonProperty("upgrade_level") int upgradeLevel,
        @JsonProperty("last_update") String lastUpdate
) {
}
