package com.evefarm.ui;

import com.evefarm.service.OreShopping.Purchase;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;

import java.util.List;

final class OrePurchasesTableModel extends ColumnTableModel<Purchase> {

    private static final List<ColumnDef<Purchase>> COLUMNS = List.of(
            new ColumnDef<>("item", "Buy", EveEntity.class,
                    purchase -> EveEntity.item(purchase.name(), purchase.typeId()),
                    "What to buy. Double-click to see its price history"),
            new ColumnDef<>("units", "Units", Count.class, purchase -> new Count(purchase.units()),
                    "How many to buy"),
            new ColumnDef<>("price", "Price", Isk.class, purchase -> Isk.of(purchase.unitPrice()),
                    "What one of them costs from the lowest sell orders"),
            new ColumnDef<>("cost", "Cost", Isk.class, purchase -> Isk.of(purchase.cost()).withoutCents(),
                    "What all of them cost"),
            new ColumnDef<>("volume", "Volume", String.class,
                    purchase -> OreValuesTableModel.number(purchase.volume()) + " m3", "How much room they take"),
            new ColumnDef<>("then", "Then", String.class, purchase -> purchase.ore() ? "Refine" : "Use as it is",
                    "What to do with it once you have it"));

    OrePurchasesTableModel() {
        super(COLUMNS);
    }
}
