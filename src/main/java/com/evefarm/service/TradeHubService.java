package com.evefarm.service;

import com.evefarm.esi.dto.MarketOrderDto;
import com.evefarm.model.SellingFees;
import com.evefarm.model.TradeHub;
import com.evefarm.service.HubMarket.Fill;
import com.evefarm.util.Parallel;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

public final class TradeHubService {

    private static final Logger LOG = Logger.getLogger(TradeHubService.class.getName());
    static final double NEAR_THE_TOP = 0.9;
    private static final SellingFees NO_FEES = new SellingFees(null, 0, 0);

    public record Market(TradeHub hub, List<MarketOrderDto> orders, Map<Long, Integer> jumpsToHub,
                         Double soldPerDay, Integer jumps, String failure) {

        static Market failed(TradeHub hub, String failure) {
            return new Market(hub, List.of(), Map.of(), null, null, failure);
        }
    }

    public record Row(TradeHub hub, Integer jumps, Double lowestSell, long listed, Double highestBuy,
                      long sellableNow, Double soldPerDay, Double sellOrderProfit, Double buyOrderProfit,
                      String failure) {

        public Double bestProfit() {
            if (sellOrderProfit == null) {
                return buyOrderProfit;
            }
            return buyOrderProfit == null ? sellOrderProfit : Math.max(sellOrderProfit, buyOrderProfit);
        }
    }

    public record Best(Row row, boolean sellOrder, double profit) {
    }

    private final RegionOrders regionOrders;
    private final MarketHistoryService marketHistoryService;
    private final JumpCounter jumpCounter;

    public TradeHubService(RegionOrders regionOrders, MarketHistoryService marketHistoryService,
                           JumpCounter jumpCounter) {
        this.regionOrders = regionOrders;
        this.marketHistoryService = marketHistoryService;
        this.jumpCounter = jumpCounter;
    }

    public List<Market> markets(int typeId, Long buildSystemId) {
        return Parallel.map(List.of(TradeHub.values()), TradeHub.values().length,
                hub -> market(hub, typeId, buildSystemId));
    }

    private Market market(TradeHub hub, int typeId, Long buildSystemId) {
        List<MarketOrderDto> all;
        try {
            all = regionOrders.read(hub.regionId(), typeId, false).orders();
        } catch (RuntimeException e) {
            LOG.warning("Couldn't read the market of " + hub.label() + ": " + e.getMessage());
            return Market.failed(hub, e.getMessage());
        }
        Map<Long, Integer> jumpsToHub = jumpCounter.toSystem(HubMarket.systemsToMeasure(all, hub), hub.systemId());
        Double soldPerDay = marketHistoryService.dailyVolumes(hub.regionId(), List.of(typeId)).get(typeId);
        return new Market(hub, all, jumpsToHub, soldPerDay, jumps(buildSystemId, hub), null);
    }

    private Integer jumps(Long buildSystemId, TradeHub hub) {
        return buildSystemId == null ? null
                : jumpCounter.toSystem(List.of(buildSystemId), hub.systemId()).get(buildSystemId);
    }

    public static List<Row> rows(List<Market> markets) {
        return markets.stream().map(market -> row(market, 0, 0, NO_FEES)).toList();
    }

    public static List<Row> rows(List<Market> markets, long units, double totalCost,
                                 Map<TradeHub, SellingFees> fees) {
        return markets.stream().map(market -> row(market, units, totalCost, fees.get(market.hub()))).toList();
    }

    static Row row(Market market, long units, double totalCost, SellingFees fees) {
        double salesTax = fees.salesTax();
        double brokerFee = fees.brokerFee();
        if (market.failure() != null) {
            return new Row(market.hub(), market.jumps(), null, 0, null, 0, null, null, null, market.failure());
        }
        List<MarketOrderDto> sells = HubMarket.sellOrders(market.orders(), market.hub());
        List<MarketOrderDto> buys = HubMarket.buyOrders(market.orders(), market.hub(), market.jumpsToHub());
        Double lowestSell = sells.isEmpty() ? null : sells.getFirst().price();
        Double highestBuy = buys.isEmpty() ? null : buys.getFirst().price();
        Double sellOrderProfit = lowestSell == null || units <= 0 ? null
                : IndustryCalculator.sell(units, lowestSell, salesTax, brokerFee).net() - totalCost;
        Fill fill = HubMarket.fill(buys, units);
        Double buyOrderProfit = units <= 0 || fill.units() < units ? null
                : fill.isk() * (1 - salesTax) - totalCost;
        long sellableNow = highestBuy == null ? 0
                : volume(buys.stream().filter(order -> order.price() >= highestBuy * NEAR_THE_TOP).toList());
        return new Row(market.hub(), market.jumps(), lowestSell, volume(sells), highestBuy, sellableNow,
                market.soldPerDay(), sellOrderProfit, buyOrderProfit, null);
    }

    private static long volume(List<MarketOrderDto> orders) {
        return orders.stream().mapToLong(MarketOrderDto::volumeRemain).sum();
    }

    public static Optional<Best> best(List<Row> rows) {
        Best best = null;
        for (Row row : rows) {
            if (row.sellOrderProfit() != null && (best == null || row.sellOrderProfit() > best.profit())) {
                best = new Best(row, true, row.sellOrderProfit());
            }
            if (row.buyOrderProfit() != null && (best == null || row.buyOrderProfit() > best.profit())) {
                best = new Best(row, false, row.buyOrderProfit());
            }
        }
        return Optional.ofNullable(best);
    }
}
