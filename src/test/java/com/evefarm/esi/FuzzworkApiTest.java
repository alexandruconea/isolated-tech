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
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class FuzzworkApiTest {

    private static final String AGGREGATES = "https://market.fuzzwork.co.uk/aggregates/";
    private static final String TRITANIUM_IN_JITA = AGGREGATES + "?station=60003760&types=34";
    private static final String PRICED = """
            {"34": {"sell": {"min": "4.29"}}}""";
    private static final String ZEROS = """
            {"%d":{"buy":{"weightedAverage":0,"max":0,"min":0,"stddev":0,"median":0,"volume":0,"orderCount":0,
             "percentile":0},"sell":{"weightedAverage":0,"max":0,"min":0,"stddev":0,"median":0,"volume":0,
             "orderCount":0,"percentile":0}}}""";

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
        answers(PRICED);

        assertEquals(Map.of(), fuzzwork.fetchAggregates(List.of()));
        verifyNoMoreInteractions(web);

        fuzzwork.fetchAggregates(IntStream.rangeClosed(1, 450).boxed().toList());
        verify(web).get(AGGREGATES + "?station=60003760&types=" + ids(1, 200));
        verify(web).get(AGGREGATES + "?station=60003760&types=" + ids(201, 400));
        verify(web).get(AGGREGATES + "?station=60003760&types=" + ids(401, 450));
        verifyNoMoreInteractions(web);
    }

    @Test
    void zerosForEverythingAreAFailureAndNotPrices() {
        when(web.get(AGGREGATES + "?station=60003760&types=587")).thenReturn(body(ZEROS.formatted(587)));
        when(web.get(TRITANIUM_IN_JITA)).thenReturn(body(ZEROS.formatted(34)));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> fuzzwork.fetchAggregates(List.of(587)));

        assertTrue(error.getMessage().contains("Fuzzwork has no prices right now"), error.getMessage());
    }

    @Test
    void anItemNobodySellsIsNoFailureWhileTritaniumHasAPrice() {
        when(web.get(AGGREGATES + "?region=10000043&types=99")).thenReturn(body(ZEROS.formatted(99)));
        when(web.get(TRITANIUM_IN_JITA)).thenReturn(body(PRICED));

        Map<Integer, FuzzworkAggregateDto> prices = fuzzwork.fetchAggregates(
                MarketPlace.region(10_000_043, "Domain"), List.of(99));

        assertEquals(Set.of(99), prices.keySet());
        assertFalse(prices.get(99).sell().hasPrice());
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
