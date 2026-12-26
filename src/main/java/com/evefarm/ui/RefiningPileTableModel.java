package com.evefarm.ui;

import com.evefarm.service.OrePile.Form;
import com.evefarm.service.OreValues.Sale;
import com.evefarm.service.RefiningPlan.Line;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;

import java.util.List;

final class RefiningPileTableModel extends ColumnTableModel<Line> {

    static final String REFINED = "refined";

    private static final List<ColumnDef<Line>> COLUMNS = List.of(
            new ColumnDef<>("ore", "Ore", EveEntity.class,
                    line -> EveEntity.item(line.stack().name(), line.stack().typeId()),
                    "What you have. Double-click to see its price history"),
            new ColumnDef<>("units", "Units", Count.class, line -> new Count(line.stack().units()),
                    "How many you have"),
            new ColumnDef<>("volume", "Volume", String.class, false,
                    line -> OreValuesTableModel.number(line.stack().volume()) + " m3", "How much room they take"),
            new ColumnDef<>("yield", "Yield", String.class, false,
                    line -> OreValuesTableModel.percent(line.refiningYield()), "Your refining yield for it"),
            new ColumnDef<>(REFINED, "Refined", Isk.class, line -> sale(line, line.refined()),
                    "What you get for the materials when you refine it. A gray one has a price that can't be "
                            + "trusted: point at it to see why"),
            new ColumnDef<>("raw", "Raw", Isk.class,
                    line -> line.stack().form() == Form.RAW ? sale(line, line.asItIs()) : Isk.NONE,
                    "What you get when you sell it raw, as it is"),
            new ColumnDef<>("compressed", "Compressed", Isk.class,
                    line -> sale(line, line.stack().form() == Form.RAW ? line.compressed() : line.asItIs()),
                    "What you get when you sell it compressed"),
            new ColumnDef<>("way", "Best Way", String.class, line -> line.way() == null ? "" : line.way().toString(),
                    "Which brings more: to refine it and sell the materials, to sell it raw, or to sell it "
                            + "compressed"),
            new ColumnDef<>("leftOver", "Can't Be Refined", Count.class, false,
                    line -> line.leftOver() == 0 ? null : new Count(line.leftOver()),
                    "The units left over because they don't fill a whole portion"));

    RefiningPileTableModel() {
        super(COLUMNS);
    }

    private static Isk sale(Line line, Sale sale) {
        return OreValuesTableModel.isk(sale, line.best() == null ? Double.MAX_VALUE : line.best());
    }
}
