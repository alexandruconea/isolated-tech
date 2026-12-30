package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SdeAsteroidBeltDto(
        @JsonProperty("orbitIndex") int number,
        @JsonProperty("uniqueName") @JsonDeserialize(converter = EnglishText.class) String ownName
) {
}
