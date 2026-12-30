package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SdeCategoryDto(
        @JsonProperty("categoryID") int categoryId,
        @JsonProperty("name") @JsonDeserialize(converter = EnglishText.class) String name
) {
}
