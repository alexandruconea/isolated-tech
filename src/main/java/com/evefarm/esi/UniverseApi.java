package com.evefarm.esi;

import com.evefarm.esi.dto.StructureDto;
import com.evefarm.esi.dto.UniverseNameDto;
import com.evefarm.util.Chunks;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class UniverseApi {

    private static final String RESPONSE = "ESI universe response";
    private static final int IDS_BATCH_SIZE = 500;
    private static final int NAMES_BATCH_SIZE = 1000;

    private final EsiHttpClient client;

    public UniverseApi(EsiHttpClient client) {
        this.client = client;
    }

    public StructureDto getStructure(long structureId, String accessToken) {
        String body = client.get("/universe/structures/" + structureId + "/", accessToken, Map.of());
        return client.read(body, StructureDto.class, RESPONSE);
    }

    public Optional<Long> resolveSolarSystemId(String systemName) {
        String body = client.postJson("/universe/ids/", null, List.of(systemName));
        JsonNode systems = client.readTree(body, RESPONSE).path("systems");
        for (JsonNode system : systems) {
            if (systemName.equalsIgnoreCase(system.path("name").asText())) {
                return Optional.of(system.path("id").asLong());
            }
        }
        return Optional.empty();
    }

    public Map<String, Integer> resolveTypeIds(List<String> names) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (List<String> batch : Chunks.of(names, IDS_BATCH_SIZE)) {
            String body = client.postJson("/universe/ids/", null, batch);
            for (JsonNode type : client.readTree(body, RESPONSE).path("inventory_types")) {
                result.put(type.path("name").asText().toLowerCase(Locale.ROOT), type.path("id").asInt());
            }
        }
        return result;
    }

    public List<UniverseNameDto> resolveNames(List<Long> ids) {
        List<UniverseNameDto> result = new ArrayList<>();
        for (List<Long> batch : Chunks.of(ids, NAMES_BATCH_SIZE)) {
            String body = client.postJson("/universe/names/", null, batch);
            result.addAll(client.read(body, new TypeReference<List<UniverseNameDto>>() {
            }, RESPONSE));
        }
        return result;
    }
}
