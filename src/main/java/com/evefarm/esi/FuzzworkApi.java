package com.evefarm.esi;

import com.evefarm.esi.dto.FuzzworkAggregateDto;
import com.evefarm.esi.dto.FuzzworkBlueprintDto;
import com.evefarm.model.MarketPlace;
import com.evefarm.util.Chunks;
import com.evefarm.util.Http;
import com.evefarm.util.Json;
import com.evefarm.util.WebService;
import com.fasterxml.jackson.core.type.TypeReference;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public final class FuzzworkApi {

    private static final Logger LOG = Logger.getLogger(FuzzworkApi.class.getName());
    private static final String BASE_URL = "https://market.fuzzwork.co.uk/aggregates/";
    private static final String BLUEPRINT_URL = "https://www.fuzzwork.co.uk/blueprint/api/blueprint.php";
    private static final String STATIC_DATA_URL = "https://www.fuzzwork.co.uk/dump/latest/csv/";
    private static final int BATCH_SIZE = 200;
    private static final TypeReference<Map<Integer, FuzzworkAggregateDto>> AGGREGATES = new TypeReference<>() {
    };

    private final WebService market = new WebService("Fuzzwork Market Data");
    private final WebService staticData = new WebService("Fuzzwork's copy of EVE's data",
            new Http.Limits(Duration.ofSeconds(60), Duration.ofMinutes(15), 128));

    public Map<Integer, FuzzworkAggregateDto> fetchAggregates(List<Integer> typeIds) {
        return fetchAggregates(MarketPlace.JITA, typeIds);
    }

    public Map<Integer, FuzzworkAggregateDto> fetchAggregates(MarketPlace place, List<Integer> typeIds) {
        Map<Integer, FuzzworkAggregateDto> result = new HashMap<>();
        for (List<Integer> batch : Chunks.of(typeIds, BATCH_SIZE)) {
            String url = BASE_URL + (place.isRegion() ? "?region=" : "?station=") + place.id() + "&types="
                    + batch.stream().map(String::valueOf).collect(Collectors.joining(","));
            result.putAll(Json.read(market.get(url).text(), AGGREGATES, "the prices from Fuzzwork"));
        }
        return result;
    }

    public Optional<FuzzworkBlueprintDto> fetchBlueprintMaterials(int blueprintTypeId) {
        try {
            return Optional.ofNullable(Json.read(market.get(BLUEPRINT_URL + "?typeid=" + blueprintTypeId).text(),
                    FuzzworkBlueprintDto.class, "a blueprint from Fuzzwork"));
        } catch (IllegalStateException e) {
            LOG.log(Level.WARNING, "Couldn't read the materials of blueprint " + blueprintTypeId + " from Fuzzwork", e);
            return Optional.empty();
        }
    }

    public Http.Body fetchStaticData(String fileName) {
        return staticData.get(STATIC_DATA_URL + fileName);
    }
}
