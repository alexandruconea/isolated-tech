package com.evefarm.service;

import com.evefarm.auth.AuthService;
import com.evefarm.db.dao.MarketOrderDao;
import com.evefarm.db.dao.WalletJournalDao;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.dto.MarketOrderDto;
import com.evefarm.model.MarketOrderEntry;
import com.evefarm.model.MarketOrderRow;
import com.evefarm.model.OrderCompetition;
import com.evefarm.model.PriceMode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class MarketOrderService {

    private final AuthService authService;
    private final MarketsApi marketsApi;
    private final TypeNameCacheService typeNameCacheService;
    private final LocationNameCacheService locationNameCacheService;
    private final MarketOrderDao marketOrderDao;
    private final PriceService priceService;
    private final MarketWatchService marketWatchService;
    private final BrokerFeeMatcher brokerFeeMatcher;

    public MarketOrderService(AuthService authService, MarketsApi marketsApi,
                               TypeNameCacheService typeNameCacheService,
                               LocationNameCacheService locationNameCacheService, MarketOrderDao marketOrderDao,
                               PriceService priceService, MarketWatchService marketWatchService,
                               WalletJournalDao walletJournalDao) {
        this.authService = authService;
        this.marketsApi = marketsApi;
        this.typeNameCacheService = typeNameCacheService;
        this.locationNameCacheService = locationNameCacheService;
        this.marketOrderDao = marketOrderDao;
        this.priceService = priceService;
        this.marketWatchService = marketWatchService;
        this.brokerFeeMatcher = new BrokerFeeMatcher(walletJournalDao);
    }

    public void refreshOrdersForCharacter(long characterId) {
        String accessToken = authService.getValidAccessToken(characterId);
        List<MarketOrderDto> active = marketsApi.listCharacterOrders(characterId, accessToken);
        List<MarketOrderDto> history = marketsApi.listCharacterOrderHistory(characterId, accessToken);
        List<MarketOrderDto> orders = new ArrayList<>(active);
        orders.addAll(history);

        Set<Integer> typeIds = orders.stream().map(MarketOrderDto::typeId).collect(Collectors.toSet());
        typeNameCacheService.resolveTypes(typeIds);

        Set<Long> locationIds = orders.stream().map(MarketOrderDto::locationId).collect(Collectors.toSet());
        locationNameCacheService.resolveLocations(locationIds, characterId, accessToken);

        List<MarketOrderEntry> entries = new ArrayList<>(orders.size());
        for (MarketOrderDto order : active) {
            entries.add(entry(order, MarketOrderRow.ACTIVE));
        }
        for (MarketOrderDto order : history) {
            entries.add(entry(order, order.state() == null ? MarketOrderRow.CLOSED : order.state()));
        }
        marketOrderDao.saveForCharacter(characterId, entries);
    }

    static MarketOrderEntry entry(MarketOrderDto order, String state) {
        return new MarketOrderEntry(order.orderId(), order.typeId(), order.isBuyOrder(), order.price(),
                order.volumeRemain(), order.volumeTotal(), order.escrow(), order.locationId(), order.issued(),
                order.duration(), state, order.range(), order.minVolume());
    }

    public List<MarketOrderRow> getOrderRows(boolean includeClosed, List<MarketOrderRow> corporationRows) {
        Market market = new Market(priceService.getUnitPrices(), priceService.getUnitPrices(PriceMode.SELL_MIN),
                priceService.getUnitPrices(PriceMode.BUY_MAX), marketWatchService.latestResults());
        List<MarketOrderRow> rows = CorporationService.merged(marketOrderDao.listRows(includeClosed),
                corporationRows, MarketOrderRow::orderId);
        Map<Long, Double> brokerFees = brokerFees(rows);
        return rows.stream()
                .map(row -> completed(row, row.active() ? market : Market.UNKNOWN, brokerFees.get(row.orderId())))
                .toList();
    }

    private Map<Long, Double> brokerFees(List<MarketOrderRow> rows) {
        Map<Long, List<MarketOrderRow>> byCharacter = rows.stream()
                .filter(row -> !row.corporation())
                .collect(Collectors.groupingBy(MarketOrderRow::characterId));
        Map<Long, Double> fees = new HashMap<>();
        byCharacter.forEach((characterId, orders) -> fees.putAll(brokerFeeMatcher.matchFees(characterId, orders)));
        return fees;
    }

    private static MarketOrderRow completed(MarketOrderRow row, Market market, Double brokerFee) {
        Double marketPrice = market.prices().get(row.typeId());
        Double profit = marketPrice == null || marketPrice <= 0 ? null : row.price() - marketPrice;
        Double marginPercent = profit == null ? null : profit / marketPrice * 100;
        OrderCompetition competition = market.competition().get(row.orderId());
        double orderValue = row.price() * row.volumeTotal();
        Double feePercent = brokerFee == null || orderValue <= 0 ? null : brokerFee / orderValue * 100;
        return new MarketOrderRow(row.orderId(), row.characterId(), row.characterName(), row.typeId(),
                row.typeName(), row.groupName(), row.categoryName(), row.isBuyOrder(), row.state(), row.price(),
                row.volumeRemain(), row.volumeTotal(), row.escrow(), row.locationId(), row.locationName(),
                row.issued(), row.duration(), row.range(), row.minVolume(), row.volume(), marketPrice,
                market.sellMins().get(row.typeId()), market.buyMaxes().get(row.typeId()), marginPercent, profit,
                competition == null ? null : competition.outbid(),
                competition == null ? null : competition.bestPrice(), brokerFee, feePercent, row.corporation());
    }

    private record Market(Map<Integer, Double> prices, Map<Integer, Double> sellMins, Map<Integer, Double> buyMaxes,
                          Map<Long, OrderCompetition> competition) {

        static final Market UNKNOWN = new Market(Map.of(), Map.of(), Map.of(), Map.of());
    }
}
