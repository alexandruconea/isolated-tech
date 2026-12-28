package com.evefarm.ui.column;

import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.border.Border;
import javax.swing.table.TableColumn;
import javax.swing.table.TableModel;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Insets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

final class ColumnTitles {

    private static final String DOTS = "...";
    private static final int ROWS_READ = 100;
    private static final int CELLS_COMPARED = 20;

    private record CardTitleBorder(Border painted, Insets insets) implements Border {

        @Override
        public void paintBorder(Component title, Graphics graphics, int x, int y, int width, int height) {
            painted.paintBorder(title, graphics, x, y, width, height);
        }

        @Override
        public Insets getBorderInsets(Component title) {
            return (Insets) insets.clone();
        }

        @Override
        public boolean isBorderOpaque() {
            return painted.isBorderOpaque();
        }
    }

    private final Map<Integer, Boolean> numbersAsText = new HashMap<>();

    void place(JLabel title, JTable table, int column) {
        if (table == null || column < 0 || column >= table.getColumnCount()) {
            title.setHorizontalAlignment(SwingConstants.LEADING);
            return;
        }
        title.setHorizontalAlignment(holdsNumbers(table, column) ? SwingConstants.RIGHT : SwingConstants.LEADING);
        if (table instanceof CardTable cards) {
            title.setBorder(new CardTitleBorder(title.getBorder(), cards.titleInsets(title.getInsets(), column)));
        }
        if (onlyDotsWouldFit(title, table, column)) {
            title.setText("");
        }
    }

    private boolean holdsNumbers(JTable table, int column) {
        Class<?> type = table.getColumnClass(column);
        if (type != String.class && type != Object.class) {
            return Number.class.isAssignableFrom(type) || Numeric.class.isAssignableFrom(type);
        }
        TableModel model = table.getModel();
        int modelColumn = table.convertColumnIndexToModel(column);
        List<Object> filled = IntStream.range(0, Math.min(model.getRowCount(), ROWS_READ))
                .mapToObj(row -> model.getValueAt(row, modelColumn))
                .filter(value -> value != null && !value.toString().isBlank()).limit(CELLS_COMPARED).toList();
        if (!filled.isEmpty()) {
            long numbers = filled.stream().filter(TableStyler::looksLikeNumber).count();
            numbersAsText.put(modelColumn, 2 * numbers > filled.size());
        }
        return numbersAsText.getOrDefault(modelColumn, false);
    }

    private static boolean onlyDotsWouldFit(JLabel title, JTable table, int column) {
        TableColumn narrowed = table.getColumnModel().getColumn(column);
        if (title.getText().isEmpty() || ColumnWidthMemory.savedWidth(table, narrowed) == 0) {
            return false;
        }
        Insets around = title.getInsets();
        return title.getFontMetrics(title.getFont()).stringWidth(title.getText().charAt(0) + DOTS)
                > narrowed.getWidth() - around.left - around.right;
    }
}
