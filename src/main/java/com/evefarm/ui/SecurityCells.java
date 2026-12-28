package com.evefarm.ui;

import com.evefarm.ui.column.TableStyler;

import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Component;

final class SecurityCells extends DefaultTableCellRenderer {

    private SecurityCells() {
        setHorizontalAlignment(SwingConstants.RIGHT);
    }

    static void install(JTable table) {
        table.setDefaultRenderer(Security.class, new SecurityCells());
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus,
                                                   int row, int column) {
        super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
        if (!isSelected) {
            setBackground(TableStyler.rowBackground(table, row));
            setForeground(value instanceof Security security ? StarMapColors.ofTheme().security(security.value())
                    : table.getForeground());
        }
        return this;
    }
}
