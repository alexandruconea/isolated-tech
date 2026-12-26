package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.PriceHistoryDao;
import com.evefarm.esi.EsiException;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.dto.MarketHistoryDto;
import com.evefarm.model.PriceDay;
import com.evefarm.service.PriceHistoryService.Histories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PriceHistoryServiceTest {

    private static final long REGION = 10_000_002L;
    private static final Instant NOON = Instant.parse("2026-12-25T12:00:00Z");

    private final MarketsApi markets = mock(MarketsApi.class);
    private PriceHistoryDao dao;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        dao = new PriceHistoryDao(database);
    }

    private PriceHistoryService at(Instant now) {
        return new PriceHistoryService(markets, dao, Clock.fixed(now, ZoneOffset.UTC));
    }

    private static MarketHistoryDto day(String date, double average) {
        return new MarketHistoryDto(date, 1_000, average, average + 1, average - 1, 25);
    }

    private static PriceDay saved(String date, double average) {
        return new PriceDay(LocalDate.parse(date), average, average + 1, average - 1, 1_000, 25);
    }

    @Test
    void theHistoryIsReadOnceADay() {
        when(markets.listRegionHistory(REGION, 34)).thenReturn(List.of(day("2026-12-23", 4), day("2026-12-24", 5)));
        List<String> progress = Collections.synchronizedList(new ArrayList<>());

        Histories histories = at(NOON).read(REGION, List.of(34), LocalDate.EPOCH, (done, total) -> progress.add(done + "/" + total));

        assertEquals(List.of(saved("2026-12-23", 4), saved("2026-12-24", 5)), histories.of(34));
        assertEquals(Set.of(), histories.unread());
        assertEquals(List.of("1/1"), progress);
        clearInvocations(markets);

        assertEquals(histories, at(NOON.plusSeconds(3_600)).read(REGION, List.of(34), LocalDate.EPOCH, (done, total) -> {
        }));
        assertEquals(histories, at(NOON).saved(REGION, List.of(34), LocalDate.EPOCH));
        verifyNoInteractions(markets);
    }

    @Test
    void olderDaysStayWhenEsiNoLongerGivesThem() {
        when(markets.listRegionHistory(REGION, 34)).thenReturn(List.of(day("2025-11-01", 3), day("2026-12-24", 5)));
        at(NOON).read(REGION, List.of(34), LocalDate.EPOCH, (done, total) -> {
        });
        when(markets.listRegionHistory(REGION, 34)).thenReturn(List.of(day("2026-12-24", 5.5), day("2026-12-25", 6)));

        Histories next = at(NOON.plusSeconds(86_400)).read(REGION, List.of(34), LocalDate.EPOCH, (done, total) -> {
        });

        assertEquals(List.of(saved("2025-11-01", 3), saved("2026-12-24", 5.5), saved("2026-12-25", 6)),
                next.of(34));
    }

    @Test
    void anItemThatIsNotTradedHasNoHistoryAndIsNotAskedForAgain() {
        when(markets.listRegionHistory(anyLong(), anyInt())).thenThrow(new EsiException(404, "not found"));

        Histories histories = at(NOON).read(REGION, List.of(1), LocalDate.EPOCH, (done, total) -> {
        });

        assertEquals(List.of(), histories.of(1));
        assertEquals(Set.of(), histories.unread());
        assertEquals(Set.of(), at(NOON).saved(REGION, List.of(1), LocalDate.EPOCH).unread());
    }

    @Test
    void whatCouldNotBeReadIsCountedAndTriedAgain() {
        when(markets.listRegionHistory(REGION, 34)).thenReturn(List.of(day("2026-12-24", 5)));
        when(markets.listRegionHistory(REGION, 35)).thenThrow(new EsiException(502, "bad gateway"));
        when(markets.listRegionHistory(REGION, 36)).thenThrow(new IllegalStateException("network down"));

        Histories histories = at(NOON).read(REGION, List.of(34, 35, 36), LocalDate.EPOCH, (done, total) -> {
        });

        assertEquals(Set.of(35, 36), histories.unread());
        assertEquals(1, histories.of(34).size());
        clearInvocations(markets);
        at(NOON).read(REGION, List.of(34, 35, 36), LocalDate.EPOCH, (done, total) -> {
        });
        verify(markets).listRegionHistory(REGION, 35);
        verify(markets).listRegionHistory(REGION, 36);
    }
}
