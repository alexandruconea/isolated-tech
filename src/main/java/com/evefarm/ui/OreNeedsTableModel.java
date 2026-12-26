package com.evefarm.ui;

import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;

import java.util.List;

final class OreNeedsTableModel extends ColumnTableModel<OreNeedsTableModel.Row> {

    record Row(int typeId, String name, long needed, long leftOver, long missing) {

        long received() {
            return needed + leftOver - missing;
        }
    }

    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>("material", "Material", EveEntity.class, row -> EveEntity.item(row.name(), row.typeId()),
                    "What you need, and what else the ore gives. Double-click to see its price history"),
            new ColumnDef<>("needed", "Needed", Count.class, row -> amount(row.needed()), "How much you need"),
            new ColumnDef<>("received", "You Get", Count.class, row -> new Count(row.received()),
                    "How much the ore and what you buy directly give"),
            new ColumnDef<>("leftOver", "Left Over", Count.class, row -> amount(row.leftOver()),
                    "How much is left after what you need"),
            new ColumnDef<>("missing", "Missing", Count.class, row -> amount(row.missing()),
                    "How much couldn't be covered: not enough ore that has it is for sale"));

    OreNeedsTableModel() {
        super(COLUMNS);
    }

    private static Count amount(long value) {
        return value == 0 ? null : new Count(value);
    }
}
