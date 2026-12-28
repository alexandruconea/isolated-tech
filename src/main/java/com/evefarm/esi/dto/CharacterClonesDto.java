package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CharacterClonesDto(
        @JsonProperty("home_location") HomeLocation homeLocation,
        @JsonProperty("last_clone_jump_date") String lastCloneJumpDate,
        @JsonProperty("jump_clones") List<JumpClone> jumpClones
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HomeLocation(
            @JsonProperty("location_id") Long locationId
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record JumpClone(
            @JsonProperty("jump_clone_id") long jumpCloneId,
            @JsonProperty("location_id") Long locationId,
            @JsonProperty("name") String name,
            @JsonProperty("implants") List<Integer> implants
    ) {
    }
}
