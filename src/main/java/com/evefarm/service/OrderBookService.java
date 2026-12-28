package com.evefarm.service;

import com.evefarm.db.dao.MarketOrderDao;
import com.evefarm.esi.dto.MarketOrderDto;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarSystem;
import com.evefarm.model.TradeHub;
import com.evefarm.util.DateUtil;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class OrderBookService {

    private static final Logger LOG = Logger.getLogger(OrderBookService.class.getName());
    private static final Comparator<MarketOrderDto> CHEAPEST_FIRST =
            Comparator.comparingDouble(MarketOrderDto::price);

    private final RegionOrders regionOrders;
    private final Supplier<StarMap> stars;
    private final JumpCounter jumpCounter;
    private final StructureNames structureNames;
    private final MarketOrderDao marketOrderDao;

    public record Order(long id, Integer jumps, long units, double price, StarSystem system, long placeId,
                        String place, String range, long minimum, Instant expires, String owner) {

        public boolean isYours() {
            return owner != null;
        }
    }

    public record Book(MarketPlace asked, MarketPlace market, int typeId, TradeHub hub, List<Order> sellers,
                       List<Order> buyers, Instant readAt, List<Long> unnamed) {

        public Double lowestSell() {
            return sellers.isEmpty() ? null : sellers.getFirst().price();
        }

        public Double highestBuy() {
            return buyers.isEmpty() ? null : buyers.getFirst().price();
        }
    }

    public OrderBookService(RegionOrders regionOrders, Supplier<StarMap> stars, JumpCounter jumpCounter,
                            StructureNames structureNames, MarketOrderDao marketOrderDao) {
        this.regionOrders = regionOrders;
        this.stars = stars;
        this.jumpCounter = jumpCounter;
        this.structureNames = structureNames;
        this.marketOrderDao = marketOrderDao;
    }

    public Book read(MarketPlace place, int typeId, boolean again) {
        MarketPlace market = place.whereSold(typeId);
        TradeHub hub = hubOf(place);
        RegionOrders.Read read = regionOrders.read(market.regionId(), typeId, again);
        Map<Long, Integer> jumps = jumpCounter.toSystem(read.orders().stream().map(MarketOrderDto::systemId)
                .filter(Objects::nonNull).collect(Collectors.toSet()), hub.systemId());
        List<MarketOrderDto> sellers = market.isRegion() ? side(read.orders(), false)
                : HubMarket.sellOrders(read.orders(), hub);
        List<MarketOrderDto> buyers = market.isRegion() ? side(read.orders(), true)
                : HubMarket.buyOrders(read.orders(), hub, jumps);
        Places places = new Places(starMap(), Stream.of(sellers, buyers).flatMap(Collection::stream).toList());
        Map<Long, String> owners = marketOrderDao.ownersOfOpenOrders(typeId);
        return new Book(place, market, typeId, hub, orders(sellers, jumps, places, owners),
                orders(buyers, jumps, places, owners), read.at(), places.unnamed());
    }

    public Optional<Book> withMoreNames(Book book) {
        return structureNames.ask(book.unnamed()) ? Optional.of(read(book.asked(), book.typeId(), false))
                : Optional.empty();
    }

    private static TradeHub hubOf(MarketPlace place) {
        return Arrays.stream(TradeHub.values()).filter(hub -> hub.regionId() == place.regionId()).findFirst()
                .orElse(TradeHub.JITA);
    }

    private static List<MarketOrderDto> side(List<MarketOrderDto> orders, boolean buying) {
        return orders.stream().filter(order -> order.isBuyOrder() == buying)
                .sorted(buying ? CHEAPEST_FIRST.reversed() : CHEAPEST_FIRST).toList();
    }

    private StarMap starMap() {
        try {
            return stars.get();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "There's no star map, so the stations of the orders have no names", e);
            return new StarMap(List.of(), List.of(), List.of());
        }
    }

    private static List<Order> orders(List<MarketOrderDto> orders, Map<Long, Integer> jumps, Places places,
                                      Map<Long, String> owners) {
        return orders.stream().map(order -> new Order(order.orderId(),
                order.systemId() == null ? null : jumps.get(order.systemId()), order.volumeRemain(), order.price(),
                places.systemOf(order), order.locationId(), places.nameOf(order), order.range(),
                order.minVolume() == null ? 1 : order.minVolume(), expires(order), owners.get(order.orderId())))
                .toList();
    }

    private static Instant expires(MarketOrderDto order) {
        return order.duration() == null ? null : DateUtil.parseInstant(order.issued())
                .map(issued -> issued.plus(Duration.ofDays(order.duration()))).orElse(null);
    }

    private final class Places {

        private final StarMap map;
        private final Map<Long, String> structures;
        private final List<Long> unnamed;

        Places(StarMap map, List<MarketOrderDto> orders) {
            this.map = map;
            List<Long> unknown = orders.stream().filter(order -> station(order).isEmpty())
                    .map(MarketOrderDto::locationId).distinct().toList();
            structures = structureNames.known(unknown);
            unnamed = unknown.stream().filter(place -> !structures.containsKey(place)).toList();
        }

        List<Long> unnamed() {
            return unnamed;
        }

        StarSystem systemOf(MarketOrderDto order) {
            return order.systemId() == null ? null : map.find(order.systemId()).orElse(null);
        }

        String nameOf(MarketOrderDto order) {
            return station(order).or(() -> Optional.ofNullable(structures.get(order.locationId())))
                    .orElseGet(() -> systemOf(order) == null ? "Unknown place"
                            : "Player structure in " + systemOf(order).name());
        }

        private Optional<String> station(MarketOrderDto order) {
            return order.systemId() == null ? Optional.empty() : map.stationsIn(order.systemId()).stream()
                    .filter(station -> station.id() == order.locationId()).map(StarMap.Station::name).findFirst();
        }
    }
}
