package com.evefarm.ui;

import com.evefarm.service.PriceListService.Row;
import com.evefarm.ui.column.Change;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Isk;

import java.util.List;

final class PriceListTableModel extends ColumnTableModel<Row> {

    PriceListTableModel() {
        super(List.of(
                new ColumnDef<>("item", "Item", EveEntity.class,
                        row -> EveEntity.item(row.item().name(), row.item().typeId()), "Click it to see its prices"),
                new ColumnDef<>("price", "Price", Isk.class, row -> Isk.of(row.price()),
                        "What was paid on average on the last day it was traded"),
                new ColumnDef<>("week", "7 Days", Change.class, row -> new Change(row.week()),
                        "How much the price moved in 7 days"),
                new ColumnDef<>("month", "30 Days", Change.class, row -> new Change(row.month()),
                        "How much the price moved in 30 days"),
                new ColumnDef<>("usual", "Against 20 Days", Change.class, false, row -> new Change(row.usual()),
                        "How far the price is from the average of its last 20 days"),
                new ColumnDef<>("soldPerDay", "Sold per Day", String.class, false,
                        row -> TradeHubTableModel.perDay(row.soldPerDay()),
                        "About how many are sold in the region each day, over the last 30 days"),
                new ColumnDef<>("iskPerDay", "ISK per Day", Isk.class, false,
                        row -> row.price() == null ? Isk.NONE : Isk.of(row.price() * row.soldPerDay()).withoutCents(),
                        "About how much is spent on it in the region each day"),
                new ColumnDef<>("trend", "Trend", Sparkline.class, row -> new Sparkline(row.trend()),
                        "The average price of the last 30 days"),
                new ColumnDef<>("typeId", "Type ID", Integer.class, false, row -> row.item().typeId(),
                        "EVE's ID of the item")));
    }
}
