package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SdePlanetDto(
        @JsonProperty("solarSystemID") long solarSystemId,
        @JsonProperty("celestialIndex") int number,
        @JsonProperty("uniqueName") @JsonDeserialize(converter = EnglishText.class) String ownName,
        @JsonProperty("asteroidBeltIDs") List<Long> asteroidBeltIds
) {
}
