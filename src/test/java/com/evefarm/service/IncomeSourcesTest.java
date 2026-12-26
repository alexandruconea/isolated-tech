package com.evefarm.service;

import com.evefarm.db.dao.IndustryJobDao;
import com.evefarm.db.dao.IndustryJobDao.FinishedJob;
import com.evefarm.model.IndustryActivity;
import com.evefarm.model.TypeQuantity;
import com.evefarm.service.IncomeSources.Source;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IncomeSourcesTest {

    private static final int FULLERITE_REACTION = 46166;
    private static final int FULLERITE = 16672;
    private static final int BLUEPRINT = 1000;
    private static final int SHIP = 2000;

    @Test
    void finishedJobsCountByWhatTheirRunsMadeWhicheverNumberReactionsHave() {
        Instant done = Instant.parse("2026-11-10T10:00:00Z");
        IndustryJobDao jobs = mock(IndustryJobDao.class);
        when(jobs.findFinished(any(), any(), any())).thenReturn(List.of(
                new FinishedJob(done, 1, BLUEPRINT, SHIP, 3),
                new FinishedJob(done, 9, FULLERITE_REACTION, FULLERITE, 2),
                new FinishedJob(done, IndustryActivity.REACTION, FULLERITE_REACTION, FULLERITE, 1),
                new FinishedJob(done, 5, BLUEPRINT, BLUEPRINT, 10)));
        IndustryCatalogService catalog = mock(IndustryCatalogService.class);
        when(catalog.unitsPerRun(anyInt(), anyInt())).thenCallRealMethod();
        when(catalog.activity(FULLERITE_REACTION, IndustryActivity.REACTION)).thenReturn(Optional.of(
                new IndustryActivity(FULLERITE_REACTION, IndustryActivity.REACTION, 10_800, List.of(),
                        List.of(new TypeQuantity(FULLERITE, 200)), Map.of(), List.of())));
        PriceService prices = mock(PriceService.class);
        when(prices.getUnitPrice(anyInt())).thenReturn(OptionalDouble.of(10));
        IncomeSources sources = new IncomeSources(null, null, jobs, catalog, prices, null, null, null, null, null,
                null, null, Clock.fixed(done.plusSeconds(60), ZoneOffset.UTC));

        assertEquals(Map.of(LocalDate.of(2026, 11, 10), 3 * 10.0 + (2 + 1) * 200 * 10.0),
                sources.daily(Set.of(Source.INDUSTRY), Set.of(42L), done.minusSeconds(60)).get(Source.INDUSTRY),
                "a copying job makes nothing to sell");
    }
}
