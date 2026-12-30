package com.evefarm.ui.column;

import com.evefarm.service.ItemIconService;
import com.evefarm.ui.base.PointedRow;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.Sizes;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.TableColumnModelEvent;
import javax.swing.event.TableColumnModelListener;
import javax.swing.plaf.BorderUIResource;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

import static com.evefarm.ui.scale.Scale.px;

public final class TableStyler {

    private static final double POINTED_SHARE = 0.07;
    private static final int PACK_MARGIN = 14;
    private static final int PACK_MAX_WIDTH = 320;
    private static final int PACK_SAMPLE_ROWS = 300;
    private static final String ICON_COLUMNS_FIXED = "TableStyler.iconColumnsFixed";
    private static final Pattern NUMBER_TEXT =
            Pattern.compile("[-+]?[\\d,]*\\.?\\d+(?:%| (?:ISK(?:/LP)?|LP|m3|days?|runs?))?");

    public static void style(JTable table) {
        Sizes.rows(table, ItemIconService.RENDER_SIZE + 6);
        table.setCellSelectionEnabled(true);
        table.setFillsViewportHeight(true);
        boolean betweenRows = UIManager.getBoolean("Table.showHorizontalLines");
        table.setShowHorizontalLines(betweenRows);
        table.setShowVerticalLines(!betweenRows);
        table.setIntercellSpacing(betweenRows ? new Dimension(0, 1) : new Dimension(1, 0));
        table.setGridColor(gridColor());
        JTableHeader header = table.getTableHeader();
        if (!(header.getDefaultRenderer() instanceof DescribedHeaderRenderer)) {
            header.setDefaultRenderer(new DescribedHeaderRenderer(elsewhere(header.getDefaultRenderer()),
                    new ColumnTitles()));
        }

        DefaultTableCellRenderer stripedRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected,
                                                             boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, column);
                setHorizontalAlignment(looksLikeNumber(value) ? SwingConstants.RIGHT : SwingConstants.LEADING);
                if (!isSelected) {
                    c.setBackground(rowBackground(t, row));
                }
                return c;
            }
        };
        stripedRenderer.putClientProperty("html.disable", Boolean.TRUE);
        table.setDefaultRenderer(Object.class, stripedRenderer);

        DefaultTableCellRenderer numberRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected,
                                                             boolean hasFocus, int row, int column) {
                super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, column);
                String doubt = value instanceof Isk isk ? isk.doubt() : null;
                setToolTipText(doubt);
                if (!isSelected) {
                    setBackground(rowBackground(t, row));
                    setForeground(doubt != null ? UiColors.muted()
                            : value instanceof Signed signed ? colorOf(signed, t.getForeground())
                            : t.getForeground());
                }
                return this;
            }
        };
        numberRenderer.setHorizontalAlignment(SwingConstants.RIGHT);
        numberRenderer.putClientProperty("html.disable", Boolean.TRUE);
        for (Class<?> type : List.of(Long.class, Integer.class, Double.class, Count.class, Isk.class, Change.class)) {
            table.setDefaultRenderer(type, numberRenderer);
        }

        DefaultTableCellRenderer iconRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected,
                                                             boolean hasFocus, int row, int column) {
                super.getTableCellRendererComponent(t, null, false, false, row, column);
                setIcon(value instanceof Icon icon ? icon : null);
                setBackground(rowBackground(t, row));
                return this;
            }
        };
        iconRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        table.setDefaultRenderer(Icon.class, iconRenderer);
        if (!(table.getDefaultRenderer(Boolean.class) instanceof TickRenderer)) {
            table.setDefaultRenderer(Boolean.class, new TickRenderer(elsewhere(
                    table.getDefaultRenderer(Boolean.class))));
        }
        keepIconColumnsFixed(table);
        Scale.onChange(table, "columns", grown -> grow(table, grown));
        PointedRow.install(table);
    }

    private static TableCellRenderer elsewhere(TableCellRenderer renderer) {
        return renderer instanceof JComponent part ? (TableCellRenderer) Scale.drawnElsewhere(part) : renderer;
    }

    private static void grow(JTable table, double grown) {
        for (int col = 0; col < table.getColumnCount(); col++) {
            TableColumn column = table.getColumnModel().getColumn(col);
            int saved = ColumnWidthMemory.savedWidth(table, column);
            if (isIconColumn(table, column)) {
                fixIconWidth(table, col);
            } else {
                column.setPreferredWidth(saved > 0 ? saved : (int) Math.round(column.getPreferredWidth() * grown));
            }
        }
    }

    public static boolean isIconColumn(JTable table, TableColumn column) {
        int modelIndex = column.getModelIndex();
        return modelIndex >= 0 && modelIndex < table.getModel().getColumnCount()
                && Icon.class.isAssignableFrom(table.getModel().getColumnClass(modelIndex));
    }

    private static boolean isIconColumn(JTable table, int column) {
        return table != null && column >= 0 && column < table.getColumnCount()
                && isIconColumn(table, table.getColumnModel().getColumn(column));
    }

    private static void keepIconColumnsFixed(JTable table) {
        if (table.getClientProperty(ICON_COLUMNS_FIXED) != null) {
            return;
        }
        table.putClientProperty(ICON_COLUMNS_FIXED, Boolean.TRUE);
        for (int col = 0; col < table.getColumnCount(); col++) {
            if (isIconColumn(table, col)) {
                fixIconWidth(table, col);
            }
        }
        table.getColumnModel().addColumnModelListener(new TableColumnModelListener() {
            @Override
            public void columnAdded(TableColumnModelEvent e) {
                if (isIconColumn(table, e.getToIndex())) {
                    fixIconWidth(table, e.getToIndex());
                }
            }

            @Override
            public void columnRemoved(TableColumnModelEvent e) {
            }

            @Override
            public void columnMoved(TableColumnModelEvent e) {
            }

            @Override
            public void columnMarginChanged(ChangeEvent e) {
            }

            @Override
            public void columnSelectionChanged(ListSelectionEvent e) {
            }
        });
    }

    private static void fixIconWidth(JTable table, int col) {
        int width = table.getRowHeight();
        int rowCount = Math.min(table.getRowCount(), PACK_SAMPLE_ROWS);
        if (rowCount > 0) {
            width = 0;
            for (int row = 0; row < rowCount; row++) {
                Component comp = table.prepareRenderer(table.getCellRenderer(row, col), row, col);
                width = Math.max(width, comp.getPreferredSize().width);
            }
            width += table.getIntercellSpacing().width;
        }
        TableColumn column = table.getColumnModel().getColumn(col);
        column.setMinWidth(0);
        column.setMaxWidth(width);
        column.setMinWidth(width);
        column.setPreferredWidth(width);
    }

    static String columnDescription(JTable table, int column) {
        if (table == null || column < 0 || column >= table.getColumnCount()
                || !(table.getModel() instanceof ColumnDescriptions descriptions)) {
            return null;
        }
        String description = descriptions.columnDescription(table.convertColumnIndexToModel(column));
        return description == null || description.isBlank() ? null : description;
    }

    private record DescribedHeaderRenderer(TableCellRenderer base, ColumnTitles titles) implements TableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            Object shown = isIconColumn(table, column) ? "" : withUnit(table, column, value);
            Component component = base.getTableCellRendererComponent(table, shown, isSelected, hasFocus, row, column);
            if (component instanceof JComponent described) {
                described.setToolTipText(columnDescription(table, column));
            }
            if (component instanceof JLabel title) {
                titles.place(title, table, column);
            }
            return component;
        }
    }

    private record TickRenderer(TableCellRenderer base) implements TableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            boolean canChange = table.isCellEditable(row, column);
            if (!canChange && !Boolean.TRUE.equals(value)) {
                return table.getDefaultRenderer(Object.class).getTableCellRendererComponent(table, "", isSelected,
                        hasFocus, row, column);
            }
            Component box = base.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            box.setEnabled(canChange);
            if (!isSelected) {
                box.setBackground(rowBackground(table, row));
            }
            return box;
        }
    }

    static boolean looksLikeNumber(Object value) {
        return value instanceof String text && NUMBER_TEXT.matcher(text).matches();
    }

    static Object withUnit(JTable table, int column, Object label) {
        if (table == null || column < 0 || column >= table.getColumnCount() || label == null) {
            return label;
        }
        Class<?> type = table.getModel().getColumnClass(table.convertColumnIndexToModel(column));
        return type == Isk.class ? Isk.withUnit(label.toString()) : label;
    }

    public static Color colorOf(Signed value, Color otherwise) {
        return value.isGain() ? gainColor() : value.isLoss() ? lossColor() : otherwise;
    }

    public static Color gainColor() {
        return FlatLaf.isLafDark() ? new Color(110, 200, 120) : new Color(46, 125, 50);
    }

    public static Color lossColor() {
        return FlatLaf.isLafDark() ? new Color(255, 110, 110) : new Color(198, 40, 40);
    }

    public static void installCellPadding() {
        UIManager.put("Table.cellNoFocusBorder", new BorderUIResource(Borders.empty(1, 4, 1, 4)));
        for (String key : new String[]{"Table.focusCellHighlightBorder", "Table.focusSelectedCellHighlightBorder"}) {
            Border focus = UIManager.getBorder(key);
            if (focus != null) {
                UIManager.put(key, new BorderUIResource(BorderFactory.createCompoundBorder(focus,
                        Borders.empty(0, 3, 0, 3))));
            }
        }
    }

    static Color gridColor() {
        Color themed = UIManager.getLookAndFeel() instanceof FlatLaf ? UIManager.getColor("Table.gridColor") : null;
        return themed != null ? themed : new Color(196, 200, 206);
    }

    public static Color rowBackground(JTable table, int row) {
        Color chosen = table.isRowSelected(row) ? UIManager.getColor("Table.chosenRowBackground") : null;
        Color resting = chosen != null ? chosen : row % 2 == 0 ? table.getBackground() : stripeColor(table);
        return row == PointedRow.of(table) ? UiColors.blend(table.getForeground(), resting, POINTED_SHARE) : resting;
    }

    static Color stripeColor(JTable table) {
        Color themed = UIManager.getColor("Table.alternateRowColor");
        if (themed != null) {
            return themed;
        }
        Color base = table.getBackground();
        return FlatLaf.isLafDark() ? base.brighter() : new Color(247, 248, 250);
    }

    public static void packColumns(JTable table) {
        for (int col = 0; col < table.getColumnCount(); col++) {
            TableColumn column = table.getColumnModel().getColumn(col);
            if (isIconColumn(table, column)) {
                fixIconWidth(table, col);
                continue;
            }
            int saved = ColumnWidthMemory.savedWidth(table, column);
            column.setPreferredWidth(saved > 0 ? saved : packedWidth(table, column, col));
        }
    }

    private static int packedWidth(JTable table, TableColumn column, int col) {
        TableCellRenderer headerRenderer = table.getTableHeader().getDefaultRenderer();
        Component headerComp = headerRenderer.getTableCellRendererComponent(
                table, column.getHeaderValue(), false, false, -1, col);
        int width = headerComp.getPreferredSize().width;
        if (table instanceof CardTable cards) {
            width = Math.max(width, cards.widestCell(col, PACK_SAMPLE_ROWS));
        } else {
            int rowCount = Math.min(table.getRowCount(), PACK_SAMPLE_ROWS);
            for (int row = 0; row < rowCount; row++) {
                TableCellRenderer cellRenderer = table.getCellRenderer(row, col);
                Component comp = table.prepareRenderer(cellRenderer, row, col);
                width = Math.max(width, comp.getPreferredSize().width);
            }
        }
        return Math.min(width + px(PACK_MARGIN), px(PACK_MAX_WIDTH));
    }

    public static void sizeColumnsFromSamples(JTable table, Function<Object, String> sampleForKey) {
        TableColumnModel columns = table.getColumnModel();
        for (int col = 0; col < columns.getColumnCount(); col++) {
            sizeFromSample(table, col, sampleForKey);
        }
        columns.addColumnModelListener(new TableColumnModelListener() {
            @Override
            public void columnAdded(TableColumnModelEvent e) {
                sizeFromSample(table, e.getToIndex(), sampleForKey);
            }

            @Override
            public void columnRemoved(TableColumnModelEvent e) {
            }

            @Override
            public void columnMoved(TableColumnModelEvent e) {
            }

            @Override
            public void columnMarginChanged(ChangeEvent e) {
            }

            @Override
            public void columnSelectionChanged(ListSelectionEvent e) {
            }
        });
    }

    private static void sizeFromSample(JTable table, int col, Function<Object, String> sampleForKey) {
        TableColumn column = table.getColumnModel().getColumn(col);
        int saved = ColumnWidthMemory.savedWidth(table, column);
        if (saved > 0) {
            column.setPreferredWidth(saved);
            return;
        }
        Component header = table.getTableHeader().getDefaultRenderer().getTableCellRendererComponent(
                table, column.getHeaderValue(), false, false, -1, col);
        Component sample = table.getDefaultRenderer(Object.class).getTableCellRendererComponent(
                table, sampleForKey.apply(column.getIdentifier()), false, false, 0, 0);
        int width = Math.max(header.getPreferredSize().width, sample.getPreferredSize().width);
        column.setPreferredWidth(Math.min(width + px(PACK_MARGIN), px(PACK_MAX_WIDTH)));
    }

    private TableStyler() {
    }
}
