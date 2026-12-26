package com.evefarm.ui;

import com.evefarm.model.Refinery.Implant;
import com.evefarm.service.RefiningGroup;
import com.evefarm.service.RefiningService.Refiner;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;

import java.util.ArrayList;
import java.util.List;

final class RefiningYieldsTableModel extends ColumnTableModel<Refiner> {

    RefiningYieldsTableModel() {
        super(yieldColumns());
    }

    private static List<ColumnDef<Refiner>> yieldColumns() {
        List<ColumnDef<Refiner>> columns = new ArrayList<>();
        columns.add(new ColumnDef<>("name", "Character", EveEntity.class,
                refiner -> refiner.characterId() == null ? new EveEntity(refiner.name(), EveEntity.Kind.OTHER, null)
                        : EveEntity.character(refiner.name(), refiner.characterId()),
                "Your characters, compared with all the refining skills at V"));
        columns.add(new ColumnDef<>("reprocessing", "Reprocessing", Integer.class, false, Refiner::reprocessing,
                "The level of the Reprocessing skill"));
        columns.add(new ColumnDef<>("efficiency", "Reprocessing Efficiency", Integer.class, false,
                Refiner::efficiency, "The level of the Reprocessing Efficiency skill"));
        columns.add(new ColumnDef<>("implant", "Implant", String.class,
                refiner -> refiner.implant() == Implant.NONE ? "" : refiner.implant().toString(),
                "The best refining implant they have, in their head or in a jump clone"));
        for (RefiningGroup group : RefiningGroup.values()) {
            columns.add(new ColumnDef<>(group.name(), shortName(group), String.class,
                    refiner -> OreValuesTableModel.percent(group.yieldIn(refiner.refining())),
                    group + ": " + group.ores() + ". The yield is for the refinery named above"));
        }
        return columns;
    }

    static String shortName(RefiningGroup group) {
        return switch (group.kind()) {
            case ORE -> group.toString().replace(" ores", "");
            case MOON -> group.toString().replace(" moon ores", "");
            default -> group.kind().toString();
        };
    }
}
