package com.evefarm.ui;

import com.evefarm.service.ItemIconService;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.column.ColumnCopySupport;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.FlowLayout;

final class RefiningParts {

    private static final int BOX_WIDTH = 330;

    static void finish(ItemIconService itemIconService, JTable table, ColumnTableModel<?> model) {
        ColumnCopySupport.install(table, model);
        EveEntityCells.install(table, itemIconService);
    }

    static JPanel titled(String title, JTable table, JLabel note, JComponent... controls) {
        JPanel names = new JPanel(Layouts.flow(FlowLayout.LEFT, 6, 4));
        names.add(Titles.section(title));
        names.add(note);
        JPanel right = new JPanel(Layouts.flow(FlowLayout.RIGHT, 6, 0));
        for (JComponent control : controls) {
            right.add(control);
        }
        JPanel header = new JPanel(new BorderLayout());
        header.add(names, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        JPanel panel = new JPanel(Layouts.border(0, 4));
        panel.setBorder(Borders.empty(6, 0, 0, 0));
        panel.add(header, BorderLayout.NORTH);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    static JSplitPane beside(SettingsDao settings, PasteBox box, Figures figures, JComponent tables) {
        JPanel right = new JPanel(Layouts.border(0, 6));
        right.setBorder(Borders.empty(8, 4, 8, 8));
        right.add(figures, BorderLayout.NORTH);
        right.add(tables, BorderLayout.CENTER);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, box, right);
        split.setBorder(BorderFactory.createEmptyBorder());
        DividerMemory.install(split, settings, SettingsDao.REFINING_DIVIDER, BOX_WIDTH);
        return split;
    }

    private RefiningParts() {
    }
}
