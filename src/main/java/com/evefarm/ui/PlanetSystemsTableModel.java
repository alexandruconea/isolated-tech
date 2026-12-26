package com.evefarm.ui;

import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetType;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Function;

final class PlanetSystemsTableModel extends ColumnTableModel<PlanetSystemsTableModel.Row> {

    private static final String USED = "used";

    record Row(PlanetSystem system, boolean used, String colonies) {
    }

    private final BiConsumer<Long, Boolean> onUse;

    PlanetSystemsTableModel(BiConsumer<Long, Boolean> onUse) {
        super(everyColumn());
        this.onUse = onUse;
    }

    private static List<ColumnDef<Row>> ofTheSystem() {
        return List.of(
                new ColumnDef<>(USED, "Use", Boolean.class, Row::used,
                        "Tick the systems you want colonies in. The planets of a few systems can't be colonized"),
                new ColumnDef<>("system", "System", String.class, row -> row.system().name(), "The solar system"),
                new ColumnDef<>("security", "Security", String.class, row -> row.system().security(),
                        "The security of the system, or the class of the wormhole"),
                new ColumnDef<>("constellation", "Constellation", String.class, false,
                        row -> row.system().constellation(), "The constellation of the system"),
                new ColumnDef<>("region", "Region", String.class, false, row -> row.system().region(),
                        "The region of the system"),
                new ColumnDef<>("planets", "Planets", Count.class, row -> new Count(row.system().planets().size()),
                        "How many planets can be colonized"));
    }

    static <T> List<ColumnDef<T>> planetTypes(Function<T, Function<PlanetType, Long>> counts, boolean visible) {
        List<ColumnDef<T>> columns = new ArrayList<>();
        for (PlanetType type : PlanetType.values()) {
            columns.add(new ColumnDef<>("type" + type.name(), type.toString(), String.class, visible, row -> {
                long count = counts.apply(row).apply(type);
                return count == 0 ? "" : String.valueOf(count);
            }, "How many " + type.toString().toLowerCase(Locale.ROOT) + " planets there are"));
        }
        return columns;
    }

    private static List<ColumnDef<Row>> everyColumn() {
        List<ColumnDef<Row>> columns = new ArrayList<>(ofTheSystem());
        columns.addAll(planetTypes(row -> row.system()::count, true));
        columns.add(new ColumnDef<>("colonies", "Your Colonies", String.class, Row::colonies,
                "The planets where your characters have a colony"));
        return columns;
    }

    @Override
    public boolean isCellEditable(int row, int column) {
        return USED.equals(columns().get(column).key()) && !rowAt(row).system().closed();
    }

    @Override
    public void setValueAt(Object value, int row, int column) {
        if (isCellEditable(row, column) && value instanceof Boolean use) {
            onUse.accept(rowAt(row).system().id(), use);
        }
    }
}
