package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SdeTypeDto(
        @JsonProperty("typeID") int typeId,
        @JsonProperty("name") @JsonDeserialize(converter = EnglishText.class) String name,
        @JsonProperty("description") @JsonDeserialize(converter = EnglishText.class) String description,
        @JsonProperty("groupID") int groupId,
        @JsonProperty("published") boolean published,
        @JsonProperty("volume") double volume
) {
}
