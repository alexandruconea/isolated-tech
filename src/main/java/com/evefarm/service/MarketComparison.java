package com.evefarm.service;

import com.evefarm.model.MarketPrice;
import com.evefarm.model.MarketQuote;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.PriceListService.Item;

import java.util.List;
import java.util.stream.IntStream;

public final class MarketComparison {

    public record Cell(Double price, Double difference, Double spread, String doubt) {
    }

    public record Haul(int from, int to, double paid, double received) {

        public double gain() {
            return received - paid;
        }

        public double share() {
            return gain() / paid;
        }
    }

    public record Row(Item item, List<Cell> cells, Haul haul) {

        public Double haulPerCubicMetre() {
            return haul == null || item.volume() <= 0 ? null : haul.gain() / item.volume();
        }
    }

    public static List<Row> rows(List<Item> items, List<Prices> markets, int against, MarketPrice price,
                                 double salesTax) {
        return items.stream().map(item -> new Row(item,
                markets.stream().map(market -> cell(item.typeId(), market, markets.get(against), price)).toList(),
                bestHaul(item.typeId(), markets, salesTax))).toList();
    }

    private static Cell cell(int typeId, Prices market, Prices against, MarketPrice price) {
        Double here = market.price(typeId, price);
        Double there = against.price(typeId, price);
        MarketQuote quote = market.quotes().get(typeId);
        return new Cell(here, market == against || here == null || there == null || there <= 0 ? null
                : here / there - 1,
                quote == null || quote.sellMin() == null || quote.buyMax() == null ? null
                        : quote.sellMin() / quote.buyMax() - 1, market.doubt(typeId, price, 1));
    }

    static Haul bestHaul(int typeId, List<Prices> markets, double salesTax) {
        Haul best = null;
        for (int from : IntStream.range(0, markets.size()).toArray()) {
            Double paid = markets.get(from).price(typeId, MarketPrice.SELL_PERCENTILE);
            for (int to = 0; to < markets.size() && paid != null; to++) {
                Double offered = markets.get(to).price(typeId, MarketPrice.BUY_PERCENTILE);
                if (from == to || offered == null) {
                    continue;
                }
                Haul haul = new Haul(from, to, paid, offered * (1 - salesTax));
                if (haul.gain() > 0 && (best == null || haul.gain() > best.gain())) {
                    best = haul;
                }
            }
        }
        return best;
    }

    private MarketComparison() {
    }
}
