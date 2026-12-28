package com.evefarm.esi;

import com.evefarm.esi.dto.FuzzworkAggregateDto;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.TradeHub;
import com.evefarm.util.Http;
import com.evefarm.util.WebService;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class FuzzworkApiTest {

    private static final String AGGREGATES = "https://market.fuzzwork.co.uk/aggregates/";

    private final WebService web = mock(WebService.class);
    private final FuzzworkApi fuzzwork = new FuzzworkApi(web);

    @Test
    void thePricesOfAStationAndOfARegionAreAskedForDifferently() {
        answers("""
                {"34": {"buy": {"weightedAverage": "3.1", "max": "4.02", "min": "0.01", "volume": "9000",
                 "orderCount": "31", "median": "3.5", "percentile": "3.98"},
                 "sell": {"min": "4.29", "orderCount": "52"}}}""");

        FuzzworkAggregateDto tritanium = fuzzwork.fetchAggregates(List.of(34)).get(34);
        fuzzwork.fetchAggregates(MarketPlace.region(10_000_043, "Domain"), List.of(34, 35));

        assertEquals("4.02", tritanium.buy().max());
        assertEquals("4.29", tritanium.sell().min());
        assertNull(tritanium.sell().volume());
        verify(web).get(AGGREGATES + "?station=60003760&types=34");
        verify(web).get(AGGREGATES + "?region=10000043&types=34,35");
    }

    @Test
    void plexHasOneMarketForAllOfNewEden() {
        when(web.get(AGGREGATES + "?station=60008494&types=34,35")).thenReturn(body("""
                {"34": {"sell": {"min": "4.29"}}, "35": {"sell": {"min": "11.5"}}}"""));
        when(web.get(AGGREGATES + "?region=19000001&types=44992")).thenReturn(body("""
                {"44992": {"sell": {"min": "5700000"}}}"""));

        Map<Integer, FuzzworkAggregateDto> prices = fuzzwork.fetchAggregates(MarketPlace.of(TradeHub.AMARR),
                List.of(34, MarketPlace.PLEX, 35));

        assertEquals(Map.of(34, "4.29", 35, "11.5", MarketPlace.PLEX, "5700000"), prices.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, price -> price.getValue().sell().min())));
    }

    @Test
    void manyItemsAreAskedForInPartsAndNoneMeansNoQuestion() {
        answers("{}");

        assertEquals(Map.of(), fuzzwork.fetchAggregates(List.of()));
        verifyNoMoreInteractions(web);

        fuzzwork.fetchAggregates(IntStream.rangeClosed(1, 450).boxed().toList());
        verify(web).get(AGGREGATES + "?station=60003760&types=" + ids(1, 200));
        verify(web).get(AGGREGATES + "?station=60003760&types=" + ids(201, 400));
        verify(web).get(AGGREGATES + "?station=60003760&types=" + ids(401, 450));
        verifyNoMoreInteractions(web);
    }

    private static String ids(int from, int to) {
        return IntStream.rangeClosed(from, to).mapToObj(String::valueOf).collect(Collectors.joining(","));
    }

    private void answers(String text) {
        when(web.get(anyString())).thenReturn(body(text));
    }

    private static Http.Body body(String text) {
        return new Http.Body(text.getBytes(StandardCharsets.UTF_8), false, Http.Limits.USUAL);
    }
}
