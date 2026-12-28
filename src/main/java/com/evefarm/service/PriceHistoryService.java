package com.evefarm.service;

import com.evefarm.db.dao.PriceHistoryDao;
import com.evefarm.esi.EsiException;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.dto.MarketHistoryDto;
import com.evefarm.model.PriceDay;
import com.evefarm.util.Parallel;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

public final class PriceHistoryService {

    private static final Logger LOG = Logger.getLogger(PriceHistoryService.class.getName());
    private static final int PARALLEL_REQUESTS = 8;
    private static final int REREAD_DAYS = 7;

    private final MarketsApi marketsApi;
    private final PriceHistoryDao priceHistoryDao;
    private final Clock clock;

    public record Histories(List<Integer> typeIds, Map<Integer, List<PriceDay>> byType, Set<Integer> unread) {

        public List<PriceDay> of(int typeId) {
            return byType.getOrDefault(typeId, List.of());
        }
    }

    public interface Progress {
        void read(int done, int total);
    }

    public PriceHistoryService(MarketsApi marketsApi, PriceHistoryDao priceHistoryDao) {
        this(marketsApi, priceHistoryDao, Clock.systemUTC());
    }

    PriceHistoryService(MarketsApi marketsApi, PriceHistoryDao priceHistoryDao, Clock clock) {
        this.marketsApi = marketsApi;
        this.priceHistoryDao = priceHistoryDao;
        this.clock = clock;
    }

    public Histories saved(long regionId, Collection<Integer> typeIds, LocalDate from) {
        return histories(regionId, typeIds, from, missing(regionId, typeIds));
    }

    public Histories read(long regionId, Collection<Integer> typeIds, LocalDate from, Progress progress) {
        List<Integer> missing = missing(regionId, typeIds);
        if (missing.isEmpty()) {
            return histories(regionId, typeIds, from, missing);
        }
        Map<Integer, LocalDate> lastDays = priceHistoryDao.lastDays(regionId);
        Instant now = clock.instant();
        Map<Integer, List<PriceDay>> fetched = new ConcurrentHashMap<>();
        AtomicInteger done = new AtomicInteger();
        Parallel.each(missing, PARALLEL_REQUESTS, typeId -> {
            fetch(regionId, typeId, lastDays.get(typeId), fetched);
            progress.read(done.incrementAndGet(), missing.size());
        });
        priceHistoryDao.save(regionId, fetched, now);
        return histories(regionId, typeIds, from,
                missing.stream().filter(typeId -> !fetched.containsKey(typeId)).toList());
    }

    private Histories histories(long regionId, Collection<Integer> typeIds, LocalDate from, List<Integer> unread) {
        List<Integer> distinct = typeIds.stream().distinct().toList();
        return new Histories(distinct, priceHistoryDao.load(regionId, distinct, from), new TreeSet<>(unread));
    }

    private List<Integer> missing(long regionId, Collection<Integer> typeIds) {
        Instant refreshed = MarketHistoryService.lastRefresh(clock.instant());
        Map<Integer, Instant> readAt = priceHistoryDao.readAt(regionId);
        return typeIds.stream().distinct()
                .filter(typeId -> readAt.getOrDefault(typeId, Instant.EPOCH).isBefore(refreshed))
                .toList();
    }

    private void fetch(long regionId, int typeId, LocalDate lastSaved, Map<Integer, List<PriceDay>> into) {
        LocalDate from = lastSaved == null ? LocalDate.EPOCH : lastSaved.minusDays(REREAD_DAYS);
        try {
            into.put(typeId, marketsApi.listRegionHistory(regionId, typeId).stream()
                    .map(PriceHistoryService::day)
                    .filter(day -> !day.day().isBefore(from))
                    .toList());
        } catch (EsiException e) {
            if (e.isNothingThere()) {
                into.put(typeId, List.of());
            } else {
                failed(typeId, e);
            }
        } catch (RuntimeException e) {
            failed(typeId, e);
        }
    }

    private static PriceDay day(MarketHistoryDto day) {
        return new PriceDay(LocalDate.parse(day.date()), day.average(), day.highest(), day.lowest(), day.volume(),
                day.orders());
    }

    private static void failed(int typeId, RuntimeException e) {
        LOG.warning("Couldn't read the price history of type " + typeId + ": " + e.getMessage());
    }
}
