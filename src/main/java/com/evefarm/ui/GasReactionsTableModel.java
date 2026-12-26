package com.evefarm.ui;

import com.evefarm.service.GasReactionService.Ingredient;
import com.evefarm.service.GasReactionService.Row;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;
import com.evefarm.util.DateUtil;

import java.util.List;
import java.util.stream.Collectors;

final class GasReactionsTableModel extends ColumnTableModel<Row> {

    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>("product", "Reaction", EveEntity.class,
                    row -> EveEntity.item(row.product(), row.productId()),
                    "What the reaction makes. Double-click to see its price history"),
            new ColumnDef<>("gas", "Gas", String.class, row -> list(row.gases()), "The gas of one run"),
            new ColumnDef<>("others", "Also Needs", String.class, row -> list(row.others()),
                    "What else one run needs"),
            new ColumnDef<>("runs", "Runs", String.class, false, row -> OreValuesTableModel.number(row.runs()),
                    "How many runs use up the amount above, with as much of each gas as they need"),
            new ColumnDef<>("runTime", "Run Time", String.class, false, row -> DateUtil.span(row.runTime()),
                    "How long one run takes in your refinery, before the bonus of your Reactions skill"),
            new ColumnDef<>("makes", "Makes", Count.class, false, row -> new Count((long) Math.floor(row.units())),
                    "How many the amount of gas above makes"),
            new ColumnDef<>("sells", "Sells For", Isk.class,
                    row -> OreValuesTableModel.isk(row.sells(), Double.MAX_VALUE),
                    "What you get for them. A gray one has a price that can't be trusted: point at it to see why"),
            new ColumnDef<>("jobFee", "Job Fee", Isk.class, false, row -> Isk.of(row.jobFee()).withoutCents(),
                    "What the refinery asks for the runs"),
            new ColumnDef<>("costs", "Costs", Isk.class, row -> Isk.of(row.costs()).withoutCents(),
                    "What the rest of the materials and the job cost. The materials are bought at the lowest sell "
                            + "orders"),
            new ColumnDef<>("reacted", "Reacted", Isk.class, false,
                    row -> OreValuesTableModel.isk(row.reacted(), Double.MAX_VALUE),
                    "What is left for the gas: what the product sells for, less the costs"),
            new ColumnDef<>("gasSold", "Gas Sold", Isk.class,
                    row -> OreValuesTableModel.isk(row.gasSold(), Double.MAX_VALUE),
                    "What you get for the same gas when you sell it, raw or compressed, whichever brings more"),
            new ColumnDef<>("difference", "Difference", Isk.class,
                    row -> Isk.signed(row.difference()).withoutCents(),
                    "How much more the gas brings reacted than sold"),
            new ColumnDef<>("differenceShare", "Difference (%)", String.class, false, GasReactionsTableModel::share,
                    "How much more the gas brings reacted than sold, as a share of what it sells for"),
            new ColumnDef<>("iskPerM3", "ISK/m3", Isk.class, row -> Isk.of(row.perCubicMetre()),
                    "What each m3 of gas brings when it is reacted"),
            new ColumnDef<>("soldPerDay", "Sold per Day", String.class,
                    row -> TradeHubTableModel.perDay(row.soldPerDay()),
                    "About how many of the product are bought in the region each day, over the last 30 days"));

    GasReactionsTableModel() {
        super(COLUMNS);
    }

    static String list(List<Ingredient> ingredients) {
        return ingredients.stream()
                .map(ingredient -> OreValuesTableModel.number(ingredient.quantity()) + " " + ingredient.name())
                .collect(Collectors.joining(", "));
    }

    private static String share(Row row) {
        return row.difference() == null || row.gasSold().value() <= 0 ? ""
                : OreValuesTableModel.change(row.difference() / row.gasSold().value());
    }
}
