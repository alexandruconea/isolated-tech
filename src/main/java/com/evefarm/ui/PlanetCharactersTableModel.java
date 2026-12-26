package com.evefarm.ui;

import com.evefarm.service.PlanetPlanService.Candidate;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.util.RomanNumerals;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class PlanetCharactersTableModel extends ColumnTableModel<PlanetCharactersTableModel.Row> {

    private static final String USED = "used";

    record Row(Candidate candidate, boolean used) {
    }

    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>(USED, "Use", Boolean.class, Row::used, "Tick the characters who build colonies"),
            new ColumnDef<>("character", "Character", EveEntity.class,
                    row -> EveEntity.character(row.candidate().name(), row.candidate().characterId()),
                    "Your character"),
            new ColumnDef<>("colonies", "Colonies", String.class,
                    row -> row.candidate().colonies() + " of " + row.candidate().mostColonies(),
                    "The colonies the character has, out of those the skills allow"),
            new ColumnDef<>("upgrades", "Command Center Upgrades", String.class,
                    row -> level(row.candidate().upgrades()),
                    "Each level gives the command centers more CPU and power for buildings. Without it the character "
                            + "can't be planned with"),
            new ColumnDef<>("consolidation", "Interplanetary Consolidation", String.class,
                    row -> level(row.candidate().consolidation()), "Each level allows one more colony"),
            new ColumnDef<>("customsCode", "Customs Code Expertise", String.class,
                    row -> level(row.candidate().customsCode()),
                    "Each level takes a tenth off the NPC customs tax of high-sec"));

    PlanetCharactersTableModel(List<Candidate> candidates, Set<Long> leftOut) {
        super(COLUMNS);
        setRows(candidates.stream().map(candidate -> new Row(candidate, candidate.canColonise()
                && !leftOut.contains(candidate.characterId()))).toList());
    }

    private static String level(int level) {
        return level == 0 ? "Not trained" : RomanNumerals.of(level);
    }

    Set<Long> leftOut() {
        Set<Long> leftOut = new HashSet<>();
        rows().stream().filter(row -> !row.used() && row.candidate().canColonise())
                .forEach(row -> leftOut.add(row.candidate().characterId()));
        return leftOut;
    }

    @Override
    public boolean isCellEditable(int row, int column) {
        return USED.equals(columns().get(column).key()) && rowAt(row).candidate().canColonise();
    }

    @Override
    public void setValueAt(Object value, int row, int column) {
        if (isCellEditable(row, column) && value instanceof Boolean used) {
            List<Row> changed = new ArrayList<>(rows());
            changed.set(row, new Row(rowAt(row).candidate(), used));
            setRows(changed);
        }
    }
}
