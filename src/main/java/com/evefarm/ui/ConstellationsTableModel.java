package com.evefarm.ui;

import com.evefarm.model.PlanetSystem;
import com.evefarm.service.PlanetPlaces.Constellation;
import com.evefarm.service.PlanetPlan;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.stream.DoubleStream;

final class ConstellationsTableModel extends ColumnTableModel<ConstellationsTableModel.Row> {

    record Row(Constellation constellation, Integer jumps, String notHere, PlanetPlan plan) {

        private boolean isPossible() {
            return plan != null && plan.isPossible();
        }

        private long planets() {
            return constellation.systems().stream().filter(system -> !system.closed())
                    .mapToLong(system -> system.planets().size()).sum();
        }

        private String security(Function<DoubleStream, OptionalDouble> which) {
            return String.format(Locale.US, "%.1f", which.apply(constellation.systems().stream()
                    .map(PlanetSystem::security).mapToDouble(Double::parseDouble)).orElseThrow());
        }

        Double profit() {
            return isPossible() ? plan.money().profit() : null;
        }
    }

    ConstellationsTableModel(String product) {
        super(columns(product));
    }

    private static List<ColumnDef<Row>> columns(String product) {
        List<ColumnDef<Row>> columns = new ArrayList<>(List.of(
                new ColumnDef<>("name", "Constellation", String.class, row -> row.constellation().place().name(),
                        "Double-click to choose it"),
                new ColumnDef<>("region", "Region", String.class, row -> row.constellation().region(),
                        "The region it is in"),
                new ColumnDef<>("lowestSecurity", "Lowest Security", String.class,
                        row -> row.security(DoubleStream::min), "The security of its most dangerous system"),
                new ColumnDef<>("highestSecurity", "Highest Security", String.class, false,
                        row -> row.security(DoubleStream::max), "The security of its safest system"),
                new ColumnDef<>("jumps", "Jumps", Count.class,
                        row -> row.jumps() == null ? null : new Count(row.jumps()),
                        "How many jumps its closest system is from the system below"),
                new ColumnDef<>("systems", "Systems", Count.class,
                        row -> new Count(row.constellation().systems().size()), "How many systems have planets"),
                new ColumnDef<>("planets", "Planets", Count.class, row -> new Count(row.planets()),
                        "How many planets can be colonized")));
        columns.addAll(PlanetSystemsTableModel.planetTypes(row -> row.constellation()::count, false));
        columns.add(new ColumnDef<>("notHere", "Not There", String.class, Row::notHere, product == null
                ? "The raw resources none of its planets has"
                : "The raw resources " + product + " takes that none of its planets has"));
        if (product != null) {
            columns.add(new ColumnDef<>("perDay", "Makes per Day", String.class,
                    row -> row.isPossible() ? PlanetText.units(row.plan().perDay()) : "",
                    "How much " + product + " your characters can make a day there"));
            columns.add(new ColumnDef<>("profit", "ISK/Day", Isk.class,
                    row -> Isk.signed(row.profit()).withoutCents(),
                    "What that sells for, less what is bought, the customs taxes and the fees"));
            columns.add(new ColumnDef<>("colonies", "Colonies", Count.class, false,
                    row -> row.isPossible() ? new Count(row.plan().colonies().size()) : null,
                    "How many colonies that takes"));
        }
        return columns;
    }
}
