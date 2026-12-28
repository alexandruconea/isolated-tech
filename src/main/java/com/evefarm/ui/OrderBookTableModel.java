package com.evefarm.ui;

import com.evefarm.service.OrderBookService.Order;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;
import com.evefarm.util.DateUtil;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

final class OrderBookTableModel extends ColumnTableModel<Order> {

    private static final ColumnDef<Order> JUMPS = new ColumnDef<>("jumps", "Jumps", Integer.class, Order::jumps,
            "Jumps from the trade hub of the region, by the shortest route. Where the region has no trade hub, they "
                    + "are counted from Jita");
    private static final ColumnDef<Order> UNITS = new ColumnDef<>("units", "Quantity", Count.class,
            order -> new Count(order.units()), "The units left in the order");
    private static final ColumnDef<Order> PRICE = new ColumnDef<>("price", "Price", Isk.class,
            order -> Isk.of(order.price()), "The price of one unit");
    private static final ColumnDef<Order> SECURITY = new ColumnDef<>("security", "Security", Security.class,
            order -> order.system() == null ? null : Security.of(order.system().security()),
            "The security status of the solar system the order is in");
    private static final ColumnDef<Order> LOCATION = new ColumnDef<>("location", "Location", String.class,
            Order::place, "The station or structure the order is in. The names of player structures are read with your "
            + "main character, and EVE tells only those it can dock at");
    private static final ColumnDef<Order> EXPIRES = new ColumnDef<>("expires", "Expires In", String.class,
            OrderBookTableModel::left, "How long the order stays listed");
    private static final ColumnDef<Order> OWNER = new ColumnDef<>("owner", "Yours", String.class, false,
            order -> nullToEmpty(order.owner()), "The character or the corporation of yours that placed the order. "
            + "EVE doesn't tell who placed the others");
    private static final ColumnDef<Order> RANGE = new ColumnDef<>("range", "Range", String.class,
            order -> MarketOrdersTableModel.rangeInWords(order.range()),
            "How far a seller can be from the buy order: the station, the solar system, a number of jumps or the "
                    + "region");
    private static final ColumnDef<Order> MINIMUM = new ColumnDef<>("minimum", "Min. Volume", Count.class,
            order -> new Count(order.minimum()), "The fewest units a seller must sell to the buy order at once");

    private OrderBookTableModel(List<ColumnDef<Order>> columns) {
        super(columns);
    }

    static OrderBookTableModel ofSellers() {
        return new OrderBookTableModel(List.of(JUMPS, UNITS, PRICE, SECURITY, LOCATION, EXPIRES, OWNER));
    }

    static OrderBookTableModel ofBuyers() {
        return new OrderBookTableModel(List.of(JUMPS, UNITS, PRICE, SECURITY, LOCATION, RANGE, MINIMUM, EXPIRES,
                OWNER));
    }

    private static String left(Order order) {
        Duration left = order.expires() == null ? Duration.ZERO : Duration.between(Instant.now(), order.expires());
        return left.isPositive() ? DateUtil.span(left) : "";
    }
}
