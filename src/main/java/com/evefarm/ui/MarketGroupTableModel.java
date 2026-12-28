package com.evefarm.ui;

import com.evefarm.model.MarketQuote;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

final class MarketGroupTableModel extends ColumnTableModel<MarketGroupTableModel.Line> {

    record Line(Item item, String group, MarketQuote quote, Double soldPerDay) {

        private <T> T of(Function<MarketQuote, T> value) {
            return quote == null ? null : value.apply(quote);
        }
    }

    private static final List<ColumnDef<Line>> COLUMNS = List.of(
            new ColumnDef<>("item", "Item", EveEntity.class,
                    line -> EveEntity.item(line.item().name(), line.item().typeId()),
                    "The item. Double-click it to see its orders"),
            new ColumnDef<>("lowestSell", "Lowest Sell", Isk.class, line -> Isk.of(line.of(MarketQuote::sellMin)),
                    "The lowest sell order"),
            new ColumnDef<>("highestBuy", "Highest Buy", Isk.class, line -> Isk.of(line.of(MarketQuote::buyMax)),
                    "The highest buy order"),
            new ColumnDef<>("spread", "Spread", String.class, line -> HubPricesTableModel.spread(
                    line.of(MarketQuote::sellMin), line.of(MarketQuote::buyMax)),
                    "How far the highest buy order is below the lowest sell order"),
            new ColumnDef<>("forSale", "For Sale", Count.class, line -> units(line.of(MarketQuote::sellVolume)),
                    "How many are listed for sale"),
            new ColumnDef<>("wanted", "Wanted", Count.class, line -> units(line.of(MarketQuote::buyVolume)),
                    "How many the buy orders ask for"),
            new ColumnDef<>("soldPerDay", "Sold per Day", String.class,
                    line -> TradeHubTableModel.perDay(line.soldPerDay()),
                    "About how many are bought from sell orders each day in the region, over the last 30 days. It "
                            + "is read for groups of up to " + MarketGroupPane.MOST_WITH_SALES + " items"),
            new ColumnDef<>("volume", "Volume", String.class,
                    line -> String.format(Locale.US, "%,.2f m3", line.item().volume()),
                    "The volume of one unit when it is packaged, in m3"),
            new ColumnDef<>("group", "Group", String.class, Line::group, "The group of the market the item is in"),
            new ColumnDef<>("sellOrders", "Sell Orders", Integer.class, false,
                    line -> line.of(MarketQuote::sellOrders), "How many sell orders there are"),
            new ColumnDef<>("buyOrders", "Buy Orders", Integer.class, false,
                    line -> line.of(MarketQuote::buyOrders), "How many buy orders there are"),
            new ColumnDef<>("typeId", "Type ID", Integer.class, false, line -> line.item().typeId(),
                    "EVE's ID of the item type")
    );

    MarketGroupTableModel() {
        super(COLUMNS);
    }

    private static Count units(Double units) {
        return units == null ? null : new Count(Math.round(units));
    }
}
