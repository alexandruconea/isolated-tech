package com.evefarm.ui;

import com.evefarm.model.MarketPrice;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.RefinedMaterial;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.OreValues.Row;
import com.evefarm.service.OreValues.Sale;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

record OreValueLine(Row row, List<RefinedMaterial> materials, Highest highest) {

    private static final int HIGHLIGHTED = 3;

    record Highest(double refined, double raw, double compressed, double batch, double best) {

        static Highest of(List<Row> rows) {
            return new Highest(least(rows, row -> trusted(row.refined())), least(rows, row -> trusted(row.raw())),
                    least(rows, row -> trusted(row.compressed())), least(rows, row -> trusted(row.batch())),
                    least(rows, Row::best));
        }

        private static Double trusted(Sale sale) {
            return sale.counts() ? sale.value() : null;
        }

        private static double least(List<Row> rows, Function<Row, Double> value) {
            return rows.stream().map(value).filter(Objects::nonNull).sorted(Comparator.reverseOrder())
                    .limit(HIGHLIGHTED).reduce((a, b) -> b).orElse(Double.MAX_VALUE);
        }
    }

    static List<OreValueLine> of(List<Row> rows, OreCatalog catalog, Prices prices, MarketPrice price) {
        Highest highest = Highest.of(rows);
        return rows.stream()
                .sorted(Comparator.comparing(Row::best, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(row -> row.ore().name()))
                .map(row -> new OreValueLine(row, materials(row, catalog, prices, price), highest))
                .toList();
    }

    private static List<RefinedMaterial> materials(Row row, OreCatalog catalog, Prices prices, MarketPrice price) {
        return row.materials().entrySet().stream()
                .map(material -> {
                    Double each = prices.price(material.getKey(), price);
                    return new RefinedMaterial(catalog.materialName(material.getKey()), material.getValue(), 0,
                            each == null ? null : each * material.getValue());
                })
                .sorted(Comparator.comparing(RefinedMaterial::value, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }
}
