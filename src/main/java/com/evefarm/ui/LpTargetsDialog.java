package com.evefarm.ui;

import com.evefarm.model.LpTargets;
import com.evefarm.model.NpcCorporationRow;
import com.evefarm.service.EntityNameCacheService;
import com.evefarm.service.LpTargetSettings;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Sizes;
import com.evefarm.util.IskFormatter;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import java.awt.BorderLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;

final class LpTargetsDialog extends JDialog {

    private static final String REMOVE = "removeTargets";

    record Row(long corporationId, String corporationName, double iskPerLp) {
    }

    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>("corporation", "Corporation", EveEntity.class,
                    row -> EveEntity.corporation(row.corporationName(), row.corporationId()),
                    "The corporation the target is for"),
            new ColumnDef<>("target", "Target ISK/LP", String.class,
                    row -> row.iskPerLp() > 0 ? IskFormatter.formatPlain(row.iskPerLp()) : "None",
                    "The ISK per LP you aim for. None: its offers have no colors and its LP counts for nothing"));

    private final TableServices tableServices;
    private final LpTargetSettings lpTargetSettings;
    private final EntityNameCacheService entityNameCacheService;
    private final List<NpcCorporationRow> corporations;
    private final long shownCorporationId;
    private final Runnable onChanged;
    private final ColumnTableModel<Row> model = new ColumnTableModel<>(COLUMNS);
    private final JTable table = new JTable(model);
    private final JLabel othersLabel = new JLabel();
    private final JButton addButton = new JButton("Add...", Icons.ADD);
    private final JButton editButton = new JButton("Edit...", Icons.EDIT);
    private final JButton removeButton = new JButton("Remove", Icons.REMOVE);

    LpTargetsDialog(Window owner, TableServices tableServices, LpTargetSettings lpTargetSettings,
                    EntityNameCacheService entityNameCacheService, List<NpcCorporationRow> corporations,
                    long shownCorporationId, Runnable onChanged) {
        super(owner, "ISK/LP Targets", ModalityType.APPLICATION_MODAL);
        this.tableServices = tableServices;
        this.lpTargetSettings = lpTargetSettings;
        this.entityNameCacheService = entityNameCacheService;
        this.corporations = corporations;
        this.shownCorporationId = shownCorporationId;
        this.onChanged = onChanged;
        buildUi();
        reload();
        TableStyler.packColumns(table);
        pack();
        setLocationRelativeTo(owner);
    }

    static List<Row> rows(LpTargets targets, LongFunction<String> nameOf) {
        return targets.own().entrySet().stream()
                .map(target -> new Row(target.getKey(), nameOf.apply(target.getKey()), target.getValue()))
                .sorted(Comparator.comparing(Row::corporationName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private void buildUi() {
        SortableTables.withWidths(table, model, "lpTargets", tableServices.columns());
        EveEntityCells.install(table, tableServices.icons());
        EmptyHint.in(table, "No corporation has a target of its own yet.\nAdd... sets the first one.");
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        Clicks.twice(table, point -> model.shownAt(table, table.rowAtPoint(point)), this::edit);
        table.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), REMOVE);
        table.getActionMap().put(REMOVE, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                remove();
            }
        });
        JScrollPane scroll = new JScrollPane(table);
        Sizes.prefer(scroll, 440, 280);

        addButton.setToolTipText("Set the target of another corporation");
        addButton.addActionListener(e -> add());
        editButton.setToolTipText("Change the target of the selected corporation. Double-click does the same");
        editButton.addActionListener(e -> edit(selected()));
        removeButton.setToolTipText("Remove the selected targets. The corporations then have the target of every "
                + "other corporation");
        removeButton.addActionListener(e -> remove());
        othersLabel.setToolTipText("The target of the corporations that aren't in the list");
        JButton changeButton = new JButton("Change...");
        changeButton.addActionListener(e -> changeOthers());

        JPanel content = new JPanel(Layouts.border(0, 8));
        content.add(scroll, BorderLayout.CENTER);
        content.add(Rows.of(8, othersLabel, changeButton), BorderLayout.SOUTH);
        Dialogs.fill(this, content, Dialogs.closing(this, addButton, editButton, removeButton, Dialogs.close(this)));
    }

    private void reload() {
        LpTargets targets = lpTargetSettings.targets();
        Map<Long, String> names = entityNameCacheService.savedNames(targets.own().keySet());
        model.setRows(rows(targets, id -> names.getOrDefault(id, "Corporation #" + id)));
        othersLabel.setText("Every other corporation: " + (targets.byDefault() > 0
                ? LpTargetText.of(targets.byDefault()) : "no target"));
        addButton.setEnabled(!withoutTarget().isEmpty());
        updateButtons();
    }

    private void changed() {
        reload();
        onChanged.run();
    }

    private void updateButtons() {
        int selected = table.getSelectedRowCount();
        editButton.setEnabled(selected == 1);
        removeButton.setEnabled(selected > 0);
    }

    private List<NpcCorporationRow> withoutTarget() {
        LpTargets targets = lpTargetSettings.targets();
        return corporations.stream()
                .filter(corporation -> !targets.own().containsKey(corporation.corporationId()))
                .toList();
    }

    private Row selected() {
        return model.shownAt(table, table.getSelectedRow());
    }

    private void select(long corporationId) {
        for (int row = 0; row < table.getRowCount(); row++) {
            if (model.shownAt(table, row).corporationId() == corporationId) {
                table.changeSelection(row, 0, false, false);
                table.setColumnSelectionInterval(0, table.getColumnCount() - 1);
            }
        }
    }

    private void add() {
        LpTargetDialog.forNewOne(this, withoutTarget(), shownCorporationId,
                lpTargetSettings.targets().byDefault(),
                (corporation, target) -> set(corporation.corporationId(), target)).setVisible(true);
    }

    private void edit(Row row) {
        LpTargetDialog.forCorporation(this, tableServices.icons(),
                new NpcCorporationRow(row.corporationId(), row.corporationName()), row.iskPerLp(), null,
                target -> set(row.corporationId(), target)).setVisible(true);
    }

    private void set(long corporationId, double iskPerLp) {
        lpTargetSettings.set(corporationId, iskPerLp);
        changed();
        select(corporationId);
    }

    private void remove() {
        List<Row> chosen = Arrays.stream(table.getSelectedRows()).mapToObj(row -> model.shownAt(table, row)).toList();
        if (!chosen.isEmpty()) {
            chosen.forEach(row -> lpTargetSettings.remove(row.corporationId()));
            changed();
        }
    }

    private void changeOthers() {
        LpTargetDialog.forTheOthers(this, lpTargetSettings.targets().byDefault(), target -> {
            lpTargetSettings.setDefault(target);
            changed();
        }).setVisible(true);
    }
}
