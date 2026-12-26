package com.evefarm.esi;

import com.evefarm.esi.dto.PlanetDto;
import com.evefarm.esi.dto.PlanetLayoutDto;
import com.fasterxml.jackson.core.type.TypeReference;

import java.util.List;
import java.util.Map;

public final class PlanetsApi {

    private final EsiHttpClient client;

    public PlanetsApi(EsiHttpClient client) {
        this.client = client;
    }

    public List<PlanetDto> listColonies(long characterId, String accessToken) {
        String body = client.get("/characters/" + characterId + "/planets/", accessToken, Map.of());
        return client.read(body, new TypeReference<List<PlanetDto>>() {
        }, "planetary colonies");
    }

    public String readLayout(long characterId, long planetId, String accessToken) {
        return client.get("/characters/" + characterId + "/planets/" + planetId + "/", accessToken, Map.of());
    }

    public PlanetLayoutDto parseLayout(String json) {
        return client.read(json, PlanetLayoutDto.class, "a planetary colony");
    }

    public String planetName(long planetId) {
        String body = client.get("/universe/planets/" + planetId + "/", null, Map.of());
        return client.readTree(body, "a planet").path("name").asText();
    }
}
