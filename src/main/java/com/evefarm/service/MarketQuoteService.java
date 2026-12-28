package com.evefarm.service;

import com.evefarm.db.dao.MarketQuoteDao;
import com.evefarm.esi.FuzzworkApi;
import com.evefarm.esi.dto.FuzzworkAggregateDto;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketQuote;
import com.evefarm.util.Chunks;
import com.evefarm.util.Parallel;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class MarketQuoteService {

    private static final Logger LOG = Logger.getLogger(MarketQuoteService.class.getName());
    private static final int BATCH_SIZE = 200;
    private static final int PARALLEL_REQUESTS = 4;

    private final FuzzworkApi fuzzworkApi;
    private final MarketQuoteDao marketQuoteDao;
    private final Clock clock;

    public record Quotes(Map<Integer, MarketQuote> byType, Instant oldest, boolean outdated) {
    }

    public MarketQuoteService(FuzzworkApi fuzzworkApi, MarketQuoteDao marketQuoteDao) {
        this(fuzzworkApi, marketQuoteDao, Clock.systemUTC());
    }

    MarketQuoteService(FuzzworkApi fuzzworkApi, MarketQuoteDao marketQuoteDao, Clock clock) {
        this.fuzzworkApi = fuzzworkApi;
        this.marketQuoteDao = marketQuoteDao;
        this.clock = clock;
    }

    public Quotes quotes(MarketPlace place, Collection<Integer> typeIds, Duration maxAge) {
        Map<Integer, MarketQuote> quotes = marketQuoteDao.load(place.id());
        quotes.keySet().retainAll(List.copyOf(typeIds));
        Instant now = clock.instant();
        List<Integer> stale = typeIds.stream().distinct().filter(typeId -> {
            MarketQuote quote = quotes.get(typeId);
            return quote == null || !quote.fetchedAt().plus(maxAge).isAfter(now);
        }).toList();
        boolean complete = true;
        if (!stale.isEmpty()) {
            List<MarketQuote> fetched = Parallel.map(Chunks.of(stale, BATCH_SIZE), PARALLEL_REQUESTS,
                    batch -> fetchBatch(place, batch, now)).stream().flatMap(List::stream).toList();
            complete = fetched.size() == stale.size();
            marketQuoteDao.save(place.id(), fetched);
            fetched.forEach(quote -> quotes.put(quote.typeId(), quote));
        }
        Instant oldest = quotes.values().stream().map(MarketQuote::fetchedAt).min(Comparator.naturalOrder())
                .orElse(null);
        return new Quotes(quotes, oldest, !complete);
    }

    private List<MarketQuote> fetchBatch(MarketPlace place, List<Integer> typeIds, Instant now) {
        try {
            Map<Integer, FuzzworkAggregateDto> aggregates = fuzzworkApi.fetchAggregates(place, typeIds);
            return typeIds.stream().map(typeId -> quote(typeId, aggregates.get(typeId), now)).toList();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Couldn't read market prices of " + place.name(), e);
            return List.of();
        }
    }

    static MarketQuote quote(int typeId, FuzzworkAggregateDto aggregate, Instant fetchedAt) {
        FuzzworkAggregateDto.Side sell = side(aggregate == null ? null : aggregate.sell());
        FuzzworkAggregateDto.Side buy = side(aggregate == null ? null : aggregate.buy());
        return new MarketQuote(typeId, price(sell.min()), price(sell.percentile()), price(sell.median()),
                price(sell.weightedAverage()), price(buy.max()), price(buy.percentile()), price(buy.median()),
                price(buy.weightedAverage()), number(sell.volume()), number(buy.volume()),
                (int) number(sell.orderCount()), (int) number(buy.orderCount()), fetchedAt);
    }

    private static FuzzworkAggregateDto.Side side(FuzzworkAggregateDto.Side side) {
        return side != null ? side : new FuzzworkAggregateDto.Side(null, null, null, null, null, null, null);
    }

    private static Double price(String text) {
        double price = number(text);
        return price > 0 ? price : null;
    }

    private static double number(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        try {
            double number = Double.parseDouble(text);
            return Double.isFinite(number) ? number : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
