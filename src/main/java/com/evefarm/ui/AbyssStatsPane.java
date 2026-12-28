package com.evefarm.ui;

import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.model.AbyssalRun;
import com.evefarm.service.AbyssStats;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.ColumnWidthMemory;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.util.Text;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import java.util.List;

final class AbyssStatsPane {

    private static final String GROUP_BY_TIER = "Tier";
    private static final String GROUP_BY_FILAMENT = "Filament";
    private static final String GROUP_BY_FLEET = "Fleet";

    private static final List<ColumnDef<AbyssStats.Summary>> STATS_COLUMNS = List.of(
            new ColumnDef<>("group", "Group", String.class, AbyssStats.Summary::label,
                    "The tier, filament or fleet, as chosen in Group by"),
            new ColumnDef<>("runs", "Runs", Count.class, summary -> new Count(summary.runs()),
                    "How many runs"),
            new ColumnDef<>("lost", "Lost", Count.class, summary -> new Count(summary.deaths()),
                    "How many ships were lost"),
            new ColumnDef<>("loot", "Loot", Isk.class, summary -> Isk.of(summary.loot()),
                    "What the loot of all the runs is worth"),
            new ColumnDef<>("filaments", "Filaments", Isk.class,
                    summary -> Isk.of(summary.filamentCost()), "What the filaments cost"),
            new ColumnDef<>("profit", "Profit", Isk.class, summary -> Isk.signed(summary.profit()),
                    "The loot less the filaments"),
            new ColumnDef<>("averageProfit", "Avg Profit", Isk.class,
                    summary -> Isk.signed(summary.averageProfit()), "The profit of an average run"),
            new ColumnDef<>("averageTime", "Avg Time", String.class, summary -> summary.averageSeconds() == null ? ""
                    : AbyssRunsTableModel.formatDuration(Math.round(summary.averageSeconds())),
                    "How long an average run takes"),
            new ColumnDef<>("iskPerHour", "ISK/h", Isk.class,
                    summary -> summary.iskPerHour() == null ? Isk.NONE : Isk.of(summary.iskPerHour()),
                    "The profit per hour of run time"));

    private final JLabel overallLabel = new JLabel(" ");
    private final JComboBox<String> groupByCombo = new JComboBox<>(
            new String[]{GROUP_BY_TIER, GROUP_BY_FILAMENT, GROUP_BY_FLEET});
    private final ColumnTableModel<AbyssStats.Summary> statsModel = new ColumnTableModel<>(STATS_COLUMNS);
    private final JTable statsTable = new JTable(statsModel);
    private List<AbyssalRun> runs = List.of();

    AbyssStatsPane(TableColumnStateDao tableColumnStateDao) {
        groupByCombo.addActionListener(e -> showGroups());
        TableStyler.style(statsTable);
        ColumnWidthMemory.install(statsTable, "abyssStats", tableColumnStateDao);
    }

    JSplitPane below(JComponent top) {
        return StatisticsPane.below(top, overallLabel, groupByCombo, statsTable);
    }

    void show(List<AbyssalRun> shownRuns) {
        runs = shownRuns;
        AbyssStats.Summary overall = AbyssStats.overall(runs);
        if (overall.runs() == 0) {
            overallLabel.setText(" ");
        } else {
            overallLabel.setText(Text.count(overall.runs(), "run")
                    + (overall.deaths() == 0 ? "" : ", " + overall.deaths() + " lost")
                    + "  ·  Profit " + compact(overall.profit())
                    + "  ·  Average " + compact(overall.averageProfit()) + " per run"
                    + (overall.averageSeconds() == null ? ""
                    : " in " + AbyssRunsTableModel.formatDuration(Math.round(overall.averageSeconds())))
                    + (overall.iskPerHour() == null ? "" : "  ·  " + compact(overall.iskPerHour()) + "/h"));
        }
        showGroups();
    }

    private void showGroups() {
        Object groupBy = groupByCombo.getSelectedItem();
        statsModel.setRows(GROUP_BY_FILAMENT.equals(groupBy) ? AbyssStats.byFilament(runs)
                : GROUP_BY_FLEET.equals(groupBy) ? AbyssStats.byFleet(runs) : AbyssStats.byTier(runs));
        TableStyler.packColumns(statsTable);
    }

    static String compact(double isk) {
        return new CompactIskNumberFormat(2).format(isk) + " ISK";
    }
}
