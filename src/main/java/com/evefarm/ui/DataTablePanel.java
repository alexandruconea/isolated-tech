package com.evefarm.ui;

import com.evefarm.service.TableServices;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.util.Text;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.util.List;
import java.util.function.Supplier;

class DataTablePanel<R> extends TabPanel {

    final JTable table = new JTable();
    private final DataTablePanelSupport<R> support;

    DataTablePanel(TableServices tableServices, String panelKey, ColumnTableModel<R> tableModel, String oneRow,
                   String emptyText, Supplier<List<R>> rows) {
        JPanel filterBarContainer = new JPanel();
        JLabel countLabel = new JLabel(Text.count(0, oneRow));
        FilteredTable.layOut(this, filterBarContainer, new JScrollPane(table), countLabel);
        support = new DataTablePanelSupport<>(tableServices, panelKey, tableModel, table, filterBarContainer,
                countLabel, oneRow, rows);
        support.setEmptyText(emptyText);
        support.init();
    }

    @Override
    public void onShown() {
        support.reload();
    }

    @Override
    public void refreshCharacterFilter() {
        support.reload();
    }
}
