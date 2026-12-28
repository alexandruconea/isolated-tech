package com.evefarm.ui;

import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetsThere;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;

import java.util.List;
import java.util.stream.Collectors;

final class PlanetResourcesTableModel extends ColumnTableModel<PlanetResourcesTableModel.Row> {

    record Row(PlanetItem raw, PlanetItem product, long planets, String where) {
    }

    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>("resource", "Resource", EveEntity.class,
                    row -> EveEntity.item(row.raw().name(), row.raw().typeId()), "What is extracted from planets"),
            new ColumnDef<>("planets", "Planets", Count.class, row -> new Count(row.planets()),
                    "How many of the planets have it"),
            new ColumnDef<>("where", "Where", String.class, Row::where,
                    "The kinds of planet that have it, with how many there are of each"),
            new ColumnDef<>("product", "Makes", EveEntity.class,
                    row -> EveEntity.item(row.product().name(), row.product().typeId()),
                    "The P1 it is processed into"),
            new ColumnDef<>("typeId", "Type ID", Integer.class, false, row -> row.raw().typeId(),
                    "EVE's ID of the resource"));

    PlanetResourcesTableModel() {
        super(COLUMNS);
    }

    static List<Row> rows(PlanetsThere there, PlanetChains chains) {
        return chains.items(PlanetTier.RAW).stream().filter(raw -> !chains.usedIn(raw.typeId()).isEmpty())
                .map(raw -> {
                    List<PlanetType> types = PlanetType.with(raw.typeId());
                    long planets = types.stream().mapToLong(type -> there.of(type).size()).sum();
                    String where = planets == 0 ? "None here. It is on " + PlanetText.types(types)
                            : types.stream().filter(type -> !there.of(type).isEmpty())
                            .map(type -> type + " " + there.of(type).size()).collect(Collectors.joining(", "));
                    return new Row(raw, chains.item(chains.usedIn(raw.typeId()).getFirst()), planets, where);
                }).toList();
    }
}
