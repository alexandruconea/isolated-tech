package com.evefarm.esi;

import com.evefarm.esi.dto.JaniceItemDto;
import com.evefarm.util.Chunks;
import com.evefarm.util.Http;
import com.evefarm.util.Json;
import com.evefarm.util.WebService;
import com.fasterxml.jackson.core.type.TypeReference;

import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class JaniceApi {

    private static final int JITA_MARKET_ID = 2;
    private static final String URL = "https://janice.e-351.com/api/rest/v2/pricer?market=" + JITA_MARKET_ID;
    private static final int BATCH_SIZE = 100;
    private static final TypeReference<List<JaniceItemDto>> ITEMS = new TypeReference<>() {
    };

    private final WebService janice = new WebService("Janice", Duration.ofSeconds(20));

    public Map<Integer, JaniceItemDto> fetchPrices(List<Integer> typeIds, String apiKey) {
        Map<Integer, JaniceItemDto> result = new HashMap<>();
        for (List<Integer> batch : Chunks.of(typeIds, BATCH_SIZE)) {
            HttpRequest.Builder request = Http.request(URL).header("X-ApiKey", apiKey)
                    .header("Content-Type", "text/plain");
            String answer = janice.post(request, batch.stream().map(String::valueOf)
                    .collect(Collectors.joining("\r\n"))).text();
            for (JaniceItemDto item : Json.read(answer, ITEMS, "the prices from Janice")) {
                if (item.itemType() != null) {
                    result.put(item.itemType().eid(), item);
                }
            }
        }
        return result;
    }
}
