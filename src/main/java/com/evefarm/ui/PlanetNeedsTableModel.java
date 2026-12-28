package com.evefarm.ui;

import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetTier;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetPlan;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Isk;

import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;

final class PlanetNeedsTableModel extends ColumnTableModel<PlanetNeedsTableModel.Row> {

    private static final String BUY = "buy";

    record Row(int typeId, String name, PlanetTier tier, double perDay, boolean bought, boolean canChoose,
               Double price) {

        private String way() {
            return bought ? "Bought" : tier == PlanetTier.RAW ? "Extracted" : "Made";
        }

        private Isk cost() {
            return !bought || price == null ? Isk.NONE : Isk.of(perDay * price).withoutCents();
        }
    }

    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>(BUY, "Buy", Boolean.class, Row::bought,
                    "Tick what you'd rather buy than make. What can't be made there is always bought"),
            new ColumnDef<>("item", "Item", EveEntity.class, row -> EveEntity.item(row.name(), row.typeId()),
                    "What it takes, from the product down to the raw resources"),
            new ColumnDef<>("perDay", "Per Day", String.class, row -> PlanetText.units(row.perDay()),
                    "How many it takes a day"),
            new ColumnDef<>("tier", "Tier", PlanetTier.class, Row::tier,
                    "From P0, the raw resources, to P4, the most advanced products"),
            new ColumnDef<>("way", "How", String.class, false, Row::way,
                    "Whether your colonies extract it, make it, or you buy it"),
            new ColumnDef<>("cost", "ISK/Day", Isk.class, false, Row::cost, "What buying it costs a day"),
            new ColumnDef<>("typeId", "Type ID", Integer.class, false, Row::typeId, "EVE's ID of the item"));

    private final BiConsumer<Integer, Boolean> onBuy;

    PlanetNeedsTableModel(BiConsumer<Integer, Boolean> onBuy) {
        super(COLUMNS);
        this.onBuy = onBuy;
    }

    static List<Row> rows(PlanetPlan plan, PlanetChains chains, PlanetPlanSetup setup, IntFunction<Double> price) {
        return plan.needs().entrySet().stream().map(need -> {
            int typeId = need.getKey();
            PlanetTier tier = chains.tier(typeId);
            boolean bought = plan.bought().containsKey(typeId);
            return new Row(typeId, chains.name(typeId), tier, need.getValue() * PlanetPlan.HOURS_PER_DAY, bought,
                    typeId != plan.typeId() && tier != PlanetTier.RAW
                            && (!bought || setup.bought().contains(typeId)), price.apply(typeId));
        }).sorted(Comparator.comparing(Row::tier).reversed().thenComparing(Row::name)).toList();
    }

    @Override
    public boolean isCellEditable(int row, int column) {
        return BUY.equals(columns().get(column).key()) && rowAt(row).canChoose();
    }

    @Override
    public void setValueAt(Object value, int row, int column) {
        if (isCellEditable(row, column) && value instanceof Boolean buy) {
            onBuy.accept(rowAt(row).typeId(), buy);
        }
    }
}
