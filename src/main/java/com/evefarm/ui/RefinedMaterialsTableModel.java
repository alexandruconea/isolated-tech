package com.evefarm.ui;

import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;

import java.util.List;

final class RefinedMaterialsTableModel extends ColumnTableModel<RefinedMaterialsTableModel.Row> {

    record Row(int typeId, String name, long amount, Double price, double volume) {

        Double value() {
            return price == null ? null : price * amount;
        }
    }

    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>("material", "Material", EveEntity.class, row -> EveEntity.item(row.name(), row.typeId()),
                    "What the refining gives. Double-click to see its price history"),
            new ColumnDef<>("amount", "Amount", Count.class, row -> new Count(row.amount()), "How much of it you get"),
            new ColumnDef<>("price", "Price", Isk.class, row -> Isk.of(row.price()), "What one of them sells for"),
            new ColumnDef<>("value", "Value", Isk.class, row -> Isk.of(row.value()).withoutCents(),
                    "What all of it sells for, before tax and fees"),
            new ColumnDef<>("volume", "Volume", String.class,
                    row -> OreValuesTableModel.number(row.volume()) + " m3", "How much room it takes"));

    RefinedMaterialsTableModel() {
        super(COLUMNS);
    }
}
