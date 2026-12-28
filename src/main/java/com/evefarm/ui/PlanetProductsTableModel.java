package com.evefarm.ui;

import com.evefarm.model.PlanetTier;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetOption;
import com.evefarm.service.PlanetPlan.Haul;
import com.evefarm.service.PlanetPlan.Money;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;

import java.util.List;
import java.util.function.ToDoubleFunction;

final class PlanetProductsTableModel extends ColumnTableModel<PlanetProductsTableModel.Row> {

    static final String PRODUCT = "product";
    static final String PROFIT = "profit";

    record Row(PlanetOption option, String madeFrom, String notHere, String bought) {

        static Row of(PlanetOption option, PlanetChains chains) {
            return new Row(option, PlanetText.names(chains, chains.recipe(option.item().typeId()).inputs().keySet()),
                    PlanetText.names(chains, option.plan().notHere()),
                    PlanetText.names(chains, option.plan().bought().keySet()));
        }

        private boolean isPossible() {
            return option.plan().isPossible();
        }

        private Money money() {
            return option.plan().money();
        }

        private Isk isk(Double value) {
            if (!isPossible() || value == null) {
                return Isk.NONE;
            }
            return (option.doubt() == null ? Isk.signed(value) : Isk.doubted(value, option.doubt())).withoutCents();
        }

        private Isk plain(Double value) {
            return isPossible() ? Isk.of(value).withoutCents() : Isk.NONE;
        }

        private String amount(ToDoubleFunction<PlanetOption> value) {
            return isPossible() ? PlanetText.units(value.applyAsDouble(option)) : "";
        }
    }

    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>(PRODUCT, "Product", EveEntity.class,
                    row -> EveEntity.item(row.option().item().name(), row.option().item().typeId()),
                    "Double-click to see the plan for it"),
            new ColumnDef<>("tier", "Tier", PlanetTier.class, row -> row.option().tier(),
                    "From P1, made from what is extracted, to P4, the most advanced"),
            new ColumnDef<>("madeFrom", "Made From", String.class, false, Row::madeFrom, "What it takes to make it"),
            new ColumnDef<>("perDay", "Makes per Day", String.class,
                    row -> row.amount(option -> option.plan().perDay()),
                    "How many your characters can make a day there, when they make nothing else"),
            new ColumnDef<>(PROFIT, "ISK/Day", Isk.class, row -> row.isk(row.money().profit()),
                    "What it sells for, less what is bought, the customs taxes and the fees. A gray one is more than "
                            + "the market takes: point at it to see why"),
            new ColumnDef<>("perColony", "ISK/Day per Colony", Isk.class, false,
                    row -> row.isk(row.option().profitPerColony()), "What each colony brings a day"),
            new ColumnDef<>("colonies", "Colonies", Count.class,
                    row -> row.isPossible() ? new Count(row.option().plan().colonies().size()) : null,
                    "How many colonies it takes"),
            new ColumnDef<>("factories", "Factory Colonies", Count.class, false,
                    row -> row.isPossible() ? new Count(row.option().plan().factoryColonies()) : null,
                    "How many of the colonies only turn what the others bring into the product"),
            new ColumnDef<>("notHere", "Not Here", String.class, Row::notHere,
                    "The raw resources it takes that none of the planets there has"),
            new ColumnDef<>("bought", "To Buy", String.class, Row::bought,
                    "What has to be bought, because it can't be made there or because you chose to buy it"),
            new ColumnDef<>("price", "Price", Isk.class, row -> Isk.of(row.option().price()),
                    "What one sells for in the market above"),
            new ColumnDef<>("soldPerDay", "Sold per Day", Count.class,
                    row -> row.option().soldPerDay() == null ? null
                            : new Count(Math.round(row.option().soldPerDay())),
                    "About how many are bought in the region each day, over the last 30 days"),
            new ColumnDef<>("share", "Share of Market", String.class, false,
                    row -> !row.isPossible() || row.option().shareOfMarket() == null ? ""
                            : OreValuesTableModel.percent(row.option().shareOfMarket()),
                    "How much of what is bought in the region each day the plan makes"),
            new ColumnDef<>("sales", "Sales/Day", Isk.class, false, row -> row.plain(row.money().sales()),
                    "What it sells for a day, after the fees"),
            new ColumnDef<>("purchases", "Purchases/Day", Isk.class, false,
                    row -> row.plain(row.money().purchases()), "What is bought a day"),
            new ColumnDef<>("customs", "Customs Tax/Day", Isk.class, false,
                    row -> row.plain(row.money().customs()), "What the customs offices take a day"),
            new ColumnDef<>("setup", "Set-up Cost", Isk.class, row -> row.plain(row.money().setup()),
                    "What the command centers, their upgrades and all the buildings cost"),
            new ColumnDef<>("payback", "Pays Back In", String.class,
                    row -> !row.isPossible() || row.option().daysToPayBack() == null ? ""
                            : PlanetText.days(row.option().daysToPayBack()),
                    "After how many days the colonies have earned what they cost to build"),
            new ColumnDef<>("volume", "Haul per Day", String.class, false,
                    row -> row.amount(option -> option.plan().haul().volumePerDay())
                            + (row.isPossible() ? " m3" : ""), "How much you carry a day, in m3"),
            new ColumnDef<>("jumps", "Round Trip", String.class, false,
                    row -> row.isPossible() ? trip(row.option().plan().haul()) : "",
                    "How many jumps it takes to visit every colony once and come back"),
            new ColumnDef<>("typeId", "Type ID", Integer.class, false, row -> row.option().item().typeId(),
                    "EVE's ID of the product"));

    PlanetProductsTableModel() {
        super(COLUMNS);
    }

    static String trip(Haul haul) {
        return haul.systems() == 1 ? "1 system"
                : haul.systems() + " systems, " + PlanetText.jumps(haul.jumps());
    }
}
