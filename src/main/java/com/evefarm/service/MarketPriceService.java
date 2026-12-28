package com.evefarm.service;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.PriceDay;
import com.evefarm.service.PriceHistoryService.Histories;
import com.evefarm.util.Parallel;
import com.evefarm.util.Text;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MarketPriceService {

    public static final int PRICE_DAYS = 7;
    public static final int VOLUME_DAYS = 30;
    private static final int FEWEST_ORDERS = 3;
    private static final double TOO_MUCH = 1.5;
    private static final int PLACES_AT_ONCE = 3;

    private final MarketQuoteService marketQuoteService;
    private final PriceHistoryService priceHistoryService;
    private final Clock clock;

    public record Traded(Double price, double perDay, Double change) {

        static final Traded NOTHING = new Traded(null, 0, null);
    }

    public record Prices(MarketPlace place, Map<Integer, MarketQuote> quotes, Map<Integer, Traded> traded,
                         Instant readAt, boolean outdated, int untraded) {

        public static final Prices NONE = new Prices(MarketPlace.JITA, Map.of(), Map.of(), null, false, 0);

        public Double price(Integer typeId, MarketPrice price) {
            if (typeId == null) {
                return null;
            }
            if (price == MarketPrice.TRADED) {
                Traded trade = traded.get(typeId);
                return trade == null ? null : trade.price();
            }
            MarketQuote quote = quotes.get(typeId);
            return quote == null ? null : quote.price(price.mode());
        }

        public Double soldPerDay(Integer typeId) {
            Traded trade = typeId == null ? null : traded.get(typeId);
            return trade == null ? null : trade.perDay();
        }

        public Double change(Integer typeId) {
            Traded trade = typeId == null ? null : traded.get(typeId);
            return trade == null ? null : trade.change();
        }

        public String doubt(Integer typeId, MarketPrice price, double units) {
            Double value = price(typeId, price);
            if (value == null) {
                return null;
            }
            Traded trade = traded.get(typeId);
            MarketQuote quote = quotes.get(typeId);
            if (price.isBuy()) {
                return quote.buyVolume() >= units ? null
                        : "The buy orders take only " + Text.count(Math.round(quote.buyVolume()));
            }
            if (trade == null) {
                return quote == null || quote.orders(price.mode()) >= FEWEST_ORDERS ? null
                        : quote.sellOrders() == 1 ? "There is only 1 sell order"
                        : "There are only " + quote.sellOrders() + " sell orders";
            }
            if (trade.price() == null) {
                return "Nobody bought it in the last " + VOLUME_DAYS + " days";
            }
            double bought = trade.perDay() * VOLUME_DAYS;
            if (bought < units) {
                return "Only " + Text.count(Math.round(bought)) + " were bought in the last " + VOLUME_DAYS + " days";
            }
            return value <= trade.price() * TOO_MUCH ? null : String.format(Locale.US,
                    "It asks %.1f times what it really sells for, %,.2f ISK", value / trade.price(), trade.price());
        }
    }

    public MarketPriceService(MarketQuoteService marketQuoteService, PriceHistoryService priceHistoryService) {
        this(marketQuoteService, priceHistoryService, Clock.systemUTC());
    }

    MarketPriceService(MarketQuoteService marketQuoteService, PriceHistoryService priceHistoryService, Clock clock) {
        this.marketQuoteService = marketQuoteService;
        this.priceHistoryService = priceHistoryService;
        this.clock = clock;
    }

    public Prices prices(MarketPlace place, Collection<Integer> typeIds, Duration maxAge) {
        MarketQuoteService.Quotes quotes = marketQuoteService.quotes(place, typeIds, maxAge);
        Histories saved = priceHistoryService.saved(place.regionId(), typeIds, from());
        return new Prices(place, quotes.byType(), traded(saved), quotes.oldest(), quotes.outdated(),
                saved.unread().size());
    }

    public List<Prices> prices(List<MarketPlace> places, Collection<Integer> typeIds, Duration maxAge) {
        return Parallel.map(places, PLACES_AT_ONCE, place -> prices(place, typeIds, maxAge));
    }

    public Prices withTrades(Prices prices, PriceHistoryService.Progress progress) {
        Histories read = priceHistoryService.read(prices.place().regionId(), prices.quotes().keySet(), from(),
                progress);
        return new Prices(prices.place(), prices.quotes(), traded(read), prices.readAt(), prices.outdated(),
                read.unread().size());
    }

    private LocalDate from() {
        return LocalDate.now(clock.withZone(ZoneOffset.UTC)).minusDays(VOLUME_DAYS);
    }

    private Map<Integer, Traded> traded(Histories histories) {
        Map<Integer, Traded> traded = new HashMap<>();
        histories.typeIds().forEach(typeId -> {
            if (!histories.unread().contains(typeId) || !histories.of(typeId).isEmpty()) {
                traded.put(typeId, traded(histories.of(typeId)));
            }
        });
        return traded;
    }

    static Traded traded(List<PriceDay> history) {
        List<PriceDay> days = PriceTrend.withoutOutliers(history);
        if (days.isEmpty()) {
            return Traded.NOTHING;
        }
        List<PriceDay> recent = days.subList(Math.max(0, days.size() - PRICE_DAYS), days.size());
        double volume = recent.stream().mapToDouble(PriceDay::volume).sum();
        double price = volume <= 0 ? PriceTrend.averageOf(recent, PRICE_DAYS)
                : recent.stream().mapToDouble(day -> day.average() * day.volume()).sum() / volume;
        return new Traded(price, days.stream().mapToDouble(PriceDay::volume).sum() / VOLUME_DAYS,
                PriceTrend.change(days, PRICE_DAYS));
    }
}
