package com.evefarm.ui;

import com.evefarm.service.TradeHubService.Row;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Isk;
import com.evefarm.util.IskFormatter;
import com.evefarm.util.Text;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

final class HubPricesTableModel extends ColumnTableModel<Row> {

    static final String LOWEST_SELL = "lowestSell";
    static final String HIGHEST_BUY = "highestBuy";

    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>("market", "Market", String.class, row -> row.hub().label(),
                    "The trade hub: its main station, where most of the trading happens"),
            new ColumnDef<>(LOWEST_SELL, "Lowest Sell", Isk.class, row -> Isk.of(row.lowestSell()),
                    "The lowest sell order in the hub's station. The cheapest of the hubs is in bold"),
            new ColumnDef<>("listed", "For Sale", String.class, row -> units(row, row.listed()),
                    "How many are listed for sale in the hub's station"),
            new ColumnDef<>(HIGHEST_BUY, "Highest Buy", Isk.class, row -> Isk.of(row.highestBuy()),
                    "The highest buy order you can sell to in the hub's station. The best of the hubs is in bold"),
            new ColumnDef<>("sellableNow", "Sellable Now", String.class, row -> units(row, row.sellableNow()),
                    "How many you can sell to the hub's buy orders right away for no less than 90% of the "
                            + "highest one"),
            new ColumnDef<>("spread", "Spread", String.class, row -> spread(row.lowestSell(), row.highestBuy()),
                    "How far the highest buy order is below the lowest sell order"),
            new ColumnDef<>("soldPerDay", "Sold per Day", String.class,
                    row -> TradeHubTableModel.perDay(row.soldPerDay()),
                    "About how many are bought from sell orders each day in the hub's region, over the last "
                            + "30 days")
    );

    HubPricesTableModel() {
        super(COLUMNS);
    }

    private static String units(Row row, long units) {
        return row.failure() == null ? Text.count(units) : "";
    }

    static String spread(Double lowestSell, Double highestBuy) {
        return lowestSell == null || highestBuy == null || lowestSell <= 0 ? ""
                : String.format(Locale.US, "%.1f%%", (1 - highestBuy / lowestSell) * 100);
    }

    static Optional<Row> cheapest(List<Row> rows) {
        return best(rows, Row::lowestSell, Comparator.reverseOrder());
    }

    static Optional<Row> bestBuyer(List<Row> rows) {
        return best(rows, Row::highestBuy, Comparator.naturalOrder());
    }

    private static Optional<Row> best(List<Row> rows, Function<Row, Double> price, Comparator<Double> order) {
        return rows.stream().filter(row -> price.apply(row) != null).max(Comparator.comparing(price, order));
    }

    static String advice(List<Row> rows) {
        List<String> failed = rows.stream().filter(row -> row.failure() != null).map(row -> row.hub().label())
                .toList();
        if (failed.size() == rows.size()) {
            return "Couldn't read the trade hubs - see the log.";
        }
        List<String> parts = List.of(
                cheapest(rows).map(row -> "It is cheapest in " + row.hub().label() + ", "
                        + IskFormatter.format(row.lowestSell()) + ".").orElse("Nobody sells it there."),
                bestBuyer(rows).map(row -> "The buyers pay the most in " + row.hub().label() + ", "
                        + IskFormatter.format(row.highestBuy()) + ".").orElse("Nobody there wants to buy it."),
                failed.isEmpty() ? "" : "Couldn't read " + Text.listed(failed) + " - see the log.");
        return String.join(" ", parts.stream().filter(part -> !part.isEmpty()).toList());
    }
}
