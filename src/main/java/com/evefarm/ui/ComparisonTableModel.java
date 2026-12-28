package com.evefarm.ui;

import com.evefarm.model.MarketPlace;
import com.evefarm.service.MarketComparison.Row;
import com.evefarm.ui.column.Change;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Isk;

import java.util.ArrayList;
import java.util.List;

final class ComparisonTableModel extends ColumnTableModel<Row> {

    ComparisonTableModel(List<MarketPlace> markets, int against) {
        super(columns(markets, against));
    }

    private static List<ColumnDef<Row>> columns(List<MarketPlace> markets, int against) {
        List<ColumnDef<Row>> columns = new ArrayList<>();
        columns.add(new ColumnDef<>("item", "Item", EveEntity.class,
                row -> EveEntity.item(row.item().name(), row.item().typeId()),
                "Double-click to see its price history"));
        for (int i = 0; i < markets.size(); i++) {
            int index = i;
            String market = markets.get(i).toString();
            columns.add(new ColumnDef<>("market" + markets.get(i).id(), market,
                    ComparedPrice.class, row -> ComparedPrice.of(row.cells().get(index), market,
                    markets.get(against).toString()), i == against ? "The price the others are compared to"
                    : "The price here and how far it is from the one in " + markets.get(against)));
        }
        for (int i = 0; i < markets.size(); i++) {
            int index = i;
            columns.add(new ColumnDef<>("spread" + markets.get(i).id(), markets.get(i) + " Spread", Change.class,
                    false, row -> new Change(row.cells().get(index).spread()),
                    "How much more the lowest sell order asks than the highest buy order offers"));
        }
        columns.add(new ColumnDef<>("haulFrom", "Buy In", String.class,
                row -> row.haul() == null ? "" : markets.get(row.haul().from()).name(),
                "Where to buy it to haul it for a gain: from the best 5% of the sell orders"));
        columns.add(new ColumnDef<>("haulTo", "Sell In", String.class,
                row -> row.haul() == null ? "" : markets.get(row.haul().to()).name(),
                "Where to sell it then, to the best 5% of the buy orders"));
        columns.add(new ColumnDef<>("haulGain", "Haul Gain", Isk.class,
                row -> row.haul() == null ? Isk.NONE : Isk.signed(row.haul().gain()),
                "What you gain on each one when you buy it in one market and sell it to the buy orders of the other, "
                        + "after the sales tax. Empty when no market pays more than another asks"));
        columns.add(new ColumnDef<>("haulPerM3", "Haul Gain/m3", Isk.class,
                row -> Isk.signed(row.haulPerCubicMetre()), "What each m3 of your cargo hold gains"));
        columns.add(new ColumnDef<>("haulShare", "Haul Gain %", Change.class, false,
                row -> new Change(row.haul() == null ? null : row.haul().share()),
                "What you gain, out of what you pay"));
        columns.add(new ColumnDef<>("volume", "Volume", String.class, false,
                row -> OreValuesTableModel.number(row.item().volume()) + " m3", "The volume of one, in m3"));
        columns.add(new ColumnDef<>("typeId", "Type ID", Integer.class, false, row -> row.item().typeId(),
                "EVE's ID of the item"));
        return columns;
    }
}
