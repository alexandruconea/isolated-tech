package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetOption;
import com.evefarm.service.TableServices;
import com.evefarm.ui.PlanetProductsTableModel.Row;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.WrapFlowLayout;

import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntConsumer;

final class PlanetProductsTab extends JPanel {

    private static final Comparator<Row> BEST_FIRST = Comparator
            .comparing((Row row) -> !row.option().plan().isPossible())
            .thenComparing(row -> row.option().doubt() != null)
            .thenComparing(row -> row.option().plan().money().profit(),
                    Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(row -> row.option().tier(), Comparator.reverseOrder());

    private final PlanetProductsTableModel model = new PlanetProductsTableModel();
    private final JCheckBox onlyHereBox = new JCheckBox("Only what this place has everything for");
    private final transient DataTablePanelSupport<Row> support;
    private transient volatile List<Row> rows = List.of();
    private volatile boolean onlyHere;

    PlanetProductsTab(TableServices tableServices, SettingsDao settings, IntConsumer choose) {
        super(new BorderLayout());
        onlyHere = !"false".equals(settings.getOrDefault(SettingsDao.PLANET_ONLY_HERE, ""));
        onlyHereBox.setSelected(onlyHere);
        onlyHereBox.setToolTipText("Leave out the products that need a raw resource none of these planets has");
        JTable table = new WideTable();
        JPanel filterBarContainer = new JPanel();
        JLabel countLabel = new JLabel(" ");
        JPanel body = new JPanel();
        FilteredTable.layOut(body, filterBarContainer, new JScrollPane(table), countLabel);
        support = new DataTablePanelSupport<>(tableServices, "planetProducts", model, table, filterBarContainer,
                countLabel, "products", () -> rows.stream().filter(row -> !onlyHere || row.option().isAllHere())
                .toList());
        support.init();
        onlyHereBox.addActionListener(e -> {
            onlyHere = onlyHereBox.isSelected();
            settings.set(SettingsDao.PLANET_ONLY_HERE, String.valueOf(onlyHere));
            support.reload();
        });
        table.setToolTipText("Double-click a product to see the plan for it");
        Clicks.twice(table, point -> model.shownAt(table, table.rowAtPoint(point)),
                row -> choose.accept(row.option().item().typeId()));
        JPanel choices = new JPanel(new WrapFlowLayout(6, 4));
        choices.add(onlyHereBox);
        add(choices, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);
    }

    void show(List<PlanetOption> options, PlanetChains chains) {
        rows = options.stream().map(option -> Row.of(option, chains)).sorted(BEST_FIRST).toList();
        support.setEmptyText("Nothing can be made only from what these planets have.\nUntick the box above to see "
                + "what can be made when some of it is bought.");
        support.reload();
    }

    void say(String text) {
        rows = List.of();
        support.setEmptyText(text);
        support.reload();
    }
}
