package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.DailyVolumeDao;
import com.evefarm.esi.EsiException;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.dto.MarketHistoryDto;
import com.evefarm.model.LpOfferRow;
import com.evefarm.model.MarketTree;
import com.evefarm.model.MarketTreeFixture;
import com.evefarm.util.LogLines;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.evefarm.model.MarketTreeFixture.TRITANIUM;
import static com.evefarm.service.MarketHistoryService.THE_FORGE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class MarketHistoryServiceTest {

    private static final int JAGUAR = 11377;
    private static final int OLD_ITEM = 600;
    private static final Clock NOON = Clock.fixed(Instant.parse("2026-10-09T12:00:00Z"), ZoneOffset.UTC);

    private final MarketTreeService tree = mock(MarketTreeService.class);
    private final MarketsApi emblems = mock(MarketsApi.class);

    private Map<Integer, Double> soldPerDay(int notListed) {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        when(emblems.listRegionHistory(anyLong(), anyInt()))
                .thenThrow(new EsiException(400, "Type not tradable on market!"));
        doReturn(List.of(bought("2026-10-08", 60))).when(emblems).listRegionHistory(THE_FORGE, TRITANIUM);
        List<Integer> types = IntStream.concat(IntStream.of(TRITANIUM), IntStream.range(70_000, 70_000 + notListed))
                .boxed().toList();
        return new MarketHistoryService(emblems, new DailyVolumeDao(database), tree, NOON).dailyVolumes(types);
    }

    private static MarketHistoryDto bought(String date, long volume) {
        return new MarketHistoryDto(date, volume, 10.0, 10.0, 8.0, 0);
    }

    @Test
    void theDailyVolumeIsTheAverageOfTheLast30Days() {
        LocalDate lastDay = LocalDate.parse("2026-10-08");
        List<MarketHistoryDto> history = List.of(
                bought("2026-09-08", 9_000),
                bought("2026-09-09", 30),
                bought("2026-10-07", 20),
                bought("2026-10-08", 10),
                bought("2026-10-09", 5_000));

        assertEquals(2.0, MarketHistoryService.dailyVolume(history, lastDay), 1e-9);
    }

    @Test
    void onlyWhatWasBoughtFromSellOrdersCounts() {
        MarketHistoryDto mostlyFromSellOrders = new MarketHistoryDto("2026-10-08", 40, 17.5, 20.0, 10.0, 0);
        MarketHistoryDto allIntoBuyOrders = new MarketHistoryDto("2026-10-07", 30, 10.0, 20.0, 10.0, 0);
        MarketHistoryDto onePrice = new MarketHistoryDto("2026-10-06", 2, 15.0, 15.0, 15.0, 0);

        assertEquals(0.75, MarketHistoryService.boughtFromSellOrders(mostlyFromSellOrders), 1e-9);
        assertEquals(0.0, MarketHistoryService.boughtFromSellOrders(allIntoBuyOrders), 1e-9);
        assertEquals(0.5, MarketHistoryService.boughtFromSellOrders(onePrice), 1e-9,
                "one price says nothing about the side");
        assertEquals((40 * 0.75 + 0 + 2 * 0.5) / 30, MarketHistoryService.dailyVolume(
                List.of(mostlyFromSellOrders, allIntoBuyOrders, onePrice), LocalDate.parse("2026-10-08")), 1e-9);
    }

    @Test
    void theHistoryIsReadFromEsi() throws Exception {
        String json = """
                [{"average":42750638.3,"date":"2026-10-09","highest":46340000.0,"lowest":30220000.0,
                  "order_count":38,"volume":47}]
                """;

        List<MarketHistoryDto> history = new ObjectMapper().readValue(json, new TypeReference<>() {
        });

        assertEquals(List.of(new MarketHistoryDto("2026-10-09", 47, 42750638.3, 46340000.0, 30220000.0, 38)),
                history);
    }

    @Test
    void esiPublishesTheHistoryEveryDayAt1105Utc() {
        assertEquals(Instant.parse("2026-10-08T11:05:00Z"),
                MarketHistoryService.lastRefresh(Instant.parse("2026-10-09T11:04:59Z")));
        assertEquals(Instant.parse("2026-10-09T11:05:00Z"),
                MarketHistoryService.lastRefresh(Instant.parse("2026-10-09T11:05:00Z")));
    }

    @Test
    void volumesAreAskedForOnceADayAndUnknownItemsCountAsNoSales() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        MarketsApi markets = mock(MarketsApi.class);
        when(markets.listRegionHistory(THE_FORGE, JAGUAR)).thenReturn(List.of(bought("2026-10-08", 60)));
        when(markets.listRegionHistory(THE_FORGE, OLD_ITEM)).thenThrow(new EsiException(404, "Type not found"));
        Clock morning = Clock.fixed(Instant.parse("2026-10-09T12:00:00Z"), ZoneOffset.UTC);
        Clock evening = Clock.fixed(Instant.parse("2026-10-09T20:00:00Z"), ZoneOffset.UTC);
        DailyVolumeDao dao = new DailyVolumeDao(database);

        List<Integer> types = List.of(JAGUAR, OLD_ITEM);

        Map<Integer, Double> first = new MarketHistoryService(markets, dao, tree, morning).dailyVolumes(types);
        Map<Integer, Double> again = new MarketHistoryService(markets, dao, tree, evening).dailyVolumes(types);

        assertEquals(Map.of(JAGUAR, 2.0, OLD_ITEM, 0.0), first);
        assertEquals(first, again);
        verify(markets, times(1)).listRegionHistory(THE_FORGE, JAGUAR);
    }

    @Test
    void eveIsNotAskedAboutHundredsOfItemsTheMarketDoesNotList() {
        when(tree.saved()).thenReturn(MarketTreeFixture.tree());

        Map<Integer, Double> sold = soldPerDay(838);

        assertEquals(839, sold.size());
        assertEquals(2.0, sold.get(TRITANIUM));
        assertEquals(0.0, sold.get(70_000));
        verify(emblems).listRegionHistory(THE_FORGE, TRITANIUM);
        verifyNoMoreInteractions(emblems);
    }

    @Test
    void aFewItemsTheMarketDoesNotListYetAreAskedFor() {
        when(tree.saved()).thenReturn(MarketTreeFixture.tree());

        assertEquals(MarketHistoryService.FEW_REFUSALS + 1, soldPerDay(MarketHistoryService.FEW_REFUSALS).size());

        verify(emblems, times(MarketHistoryService.FEW_REFUSALS + 1)).listRegionHistory(anyLong(), anyInt());
    }

    @Test
    void withoutTheListOfTheMarketEverythingIsAskedFor() {
        when(tree.refreshIfStale()).thenThrow(new IllegalStateException("no network"));
        when(tree.saved()).thenReturn(MarketTree.EMPTY);

        try (LogLines log = new LogLines(MarketHistoryService.class.getName())) {
            assertEquals(2.0, soldPerDay(30).get(TRITANIUM));
            assertEquals(List.of("WARNING: Couldn't download which items are sold on the market"), log.all());
        }

        verify(emblems, times(31)).listRegionHistory(anyLong(), anyInt());
    }

    @Test
    void daysToSellIsTheOffersUnitsOverTheDailyVolume() {
        LpOfferRow row = new LpOfferRow(1, JAGUAR, "Jaguar", "Ship", 5, 1000, 0, 0, "", List.of(), null, "",
                List.of(), null, null, null, null, null, null, null, JAGUAR, 5, null, null, null);

        assertNull(row.daysToSell());
        assertEquals(2.5, row.withDailyVolume(2.0).daysToSell(), 1e-9);
        assertTrue(row.withDailyVolume(0.0).daysToSell().isInfinite());
    }
}
