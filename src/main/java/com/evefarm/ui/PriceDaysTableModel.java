package com.evefarm.ui;

import com.evefarm.model.PriceDay;
import com.evefarm.ui.PriceDaysTableModel.Line;
import com.evefarm.ui.column.Change;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;

import java.util.ArrayList;
import java.util.List;

final class PriceDaysTableModel extends ColumnTableModel<Line> {

    record Line(PriceDay day, Double change) {
    }

    PriceDaysTableModel() {
        super(List.of(
                new ColumnDef<>("day", "Day", String.class, line -> line.day().day().toString(),
                        "The day, in EVE time"),
                new ColumnDef<>("average", "Average", Isk.class, line -> Isk.of(line.day().average()),
                        "What was paid on average"),
                new ColumnDef<>("change", "Change", Change.class, line -> new Change(line.change()),
                        "How much the average moved from the day before in the list"),
                new ColumnDef<>("lowest", "Lowest", Isk.class, line -> Isk.of(line.day().lowest()),
                        "The lowest price paid"),
                new ColumnDef<>("highest", "Highest", Isk.class, line -> Isk.of(line.day().highest()),
                        "The highest price paid"),
                new ColumnDef<>("sold", "Sold", Count.class, line -> new Count(line.day().volume()),
                        "How many were sold in the region"),
                new ColumnDef<>("orders", "Orders", Count.class, line -> new Count(line.day().orders()),
                        "How many orders they were sold through"),
                new ColumnDef<>("traded", "ISK Traded", Isk.class,
                        line -> Isk.of(line.day().average() * line.day().volume()).withoutCents(),
                        "The average price times how many were sold")));
    }

    static List<Line> newestFirst(List<PriceDay> days) {
        List<Line> lines = new ArrayList<>();
        for (int i = days.size() - 1; i >= 0; i--) {
            double before = i == 0 ? 0 : days.get(i - 1).average();
            lines.add(new Line(days.get(i), before <= 0 ? null : days.get(i).average() / before - 1));
        }
        return lines;
    }
}
