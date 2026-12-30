package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SdeSolarSystemDto(
        @JsonProperty("name") @JsonDeserialize(converter = EnglishText.class) String name,
        @JsonProperty("planetIDs") List<Long> planetIds
) {
}
