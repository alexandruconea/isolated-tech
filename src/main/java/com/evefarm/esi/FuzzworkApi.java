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
import java.util.LinkedHashMap;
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
    private static final int TRITANIUM = 34;
    private static final TypeReference<Map<Integer, FuzzworkAggregateDto>> AGGREGATES = new TypeReference<>() {
    };

    private final WebService market;
    private final WebService staticData = new WebService("Fuzzwork's copy of EVE's data",
            new Http.Limits(Duration.ofSeconds(60), Duration.ofMinutes(15), 128));

    public FuzzworkApi() {
        this(new WebService("Fuzzwork Market Data"));
    }

    FuzzworkApi(WebService market) {
        this.market = market;
    }

    public Map<Integer, FuzzworkAggregateDto> fetchAggregates(List<Integer> typeIds) {
        return fetchAggregates(MarketPlace.JITA, typeIds);
    }

    public Map<Integer, FuzzworkAggregateDto> fetchAggregates(MarketPlace place, List<Integer> typeIds) {
        Map<Integer, FuzzworkAggregateDto> result = new HashMap<>();
        typeIds.stream().collect(Collectors.groupingBy(place::whereSold, LinkedHashMap::new, Collectors.toList()))
                .forEach((where, sold) -> Chunks.of(sold, BATCH_SIZE)
                        .forEach(batch -> result.putAll(fetchBatch(where, batch))));
        return result;
    }

    private Map<Integer, FuzzworkAggregateDto> fetchBatch(MarketPlace place, List<Integer> typeIds) {
        Map<Integer, FuzzworkAggregateDto> prices = ask(place, typeIds);
        if (!hasPrices(prices) && !hasPrices(ask(MarketPlace.JITA, List.of(TRITANIUM)))) {
            throw new IllegalStateException("Fuzzwork has no prices right now, not even for Tritanium in Jita. The "
                    + "prices saved before are kept - try again later, or choose another price provider in "
                    + "Options > Settings");
        }
        return prices;
    }

    private static boolean hasPrices(Map<Integer, FuzzworkAggregateDto> prices) {
        return prices.values().stream().anyMatch(price -> price != null
                && (price.sell() != null && price.sell().hasPrice() || price.buy() != null && price.buy().hasPrice()));
    }

    private Map<Integer, FuzzworkAggregateDto> ask(MarketPlace place, List<Integer> typeIds) {
        String url = BASE_URL + (place.isRegion() ? "?region=" : "?station=") + place.id() + "&types="
                + typeIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        return Json.read(market.get(url).text(), AGGREGATES, "the prices from Fuzzwork");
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
