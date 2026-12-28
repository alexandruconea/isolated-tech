package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.service.OrderBookService.Book;
import com.evefarm.service.OrderBookService.Order;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.column.ColumnCopySupport;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.List;

final class OrderBookPane extends JPanel {

    private static final double YOURS_SHARE = 0.16;

    private final Side sellers;
    private final Side buyers;

    OrderBookPane(TableServices tableServices, SettingsDao settings) {
        super(new BorderLayout());
        sellers = new Side("Sellers", OrderBookTableModel.ofSellers(), "marketSellers", tableServices);
        buyers = new Side("Buyers", OrderBookTableModel.ofBuyers(), "marketBuyers", tableServices);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, sellers, buyers);
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setResizeWeight(0.5);
        DividerMemory.install(split, settings, SettingsDao.MARKET_ORDERS_DIVIDER, 0.5);
        add(split, BorderLayout.CENTER);
    }

    void show(Book book, boolean fromTheTop) {
        String market = book.market().name();
        sellers.show(book.sellers(), "Nobody sells it in " + market + " now.", fromTheTop);
        buyers.show(book.buyers(), "Nobody wants to buy it in " + market + " now.", fromTheTop);
    }

    void clear(String reason) {
        sellers.show(List.of(), reason, true);
        buyers.show(List.of(), reason, true);
    }

    private static final class Side extends JPanel {

        private final JLabel amount = UiColors.mutedLabel(" ");
        private final OrderBookTableModel model;
        private final JTable table;
        private final transient EmptyHint hint;

        Side(String name, OrderBookTableModel model, String key, TableServices tableServices) {
            super(new BorderLayout(0, 2));
            this.model = model;
            table = new Orders(model);
            SortableTables.withColumnChooser(table, model, key, tableServices.columns());
            SecurityCells.install(table);
            ColumnCopySupport.install(table, model);
            hint = EmptyHint.in(table);
            JPanel head = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
            head.add(Titles.section(name));
            head.add(amount);
            add(head, BorderLayout.NORTH);
            add(new JScrollPane(table), BorderLayout.CENTER);
        }

        void show(List<Order> orders, String whenEmpty, boolean fromTheTop) {
            hint.say(whenEmpty);
            amount.setText(orders.isEmpty() ? " " : Text.count(orders.size(), "order") + ", "
                    + Text.count(orders.stream().mapToLong(Order::units).sum(), "unit"));
            model.setRows(orders);
            TableStyler.packColumns(table);
            if (fromTheTop) {
                table.scrollRectToVisible(new Rectangle(0, 0, 1, 1));
            }
        }
    }

    private static final class Orders extends WideTable {

        private final OrderBookTableModel model;

        private Orders(OrderBookTableModel model) {
            this.model = model;
        }

        @Override
        public Component prepareRenderer(TableCellRenderer renderer, int row, int column) {
            Component cell = super.prepareRenderer(renderer, row, column);
            if (cell instanceof JLabel label && getColumnClass(column) == String.class) {
                label.setHorizontalAlignment(SwingConstants.LEADING);
            }
            if (model.shownAt(this, row).isYours()) {
                cell.setFont(getFont().deriveFont(Font.BOLD));
                if (!isCellSelected(row, column)) {
                    cell.setBackground(UiColors.blend(Icons.accent(), TableStyler.rowBackground(this, row),
                            YOURS_SHARE));
                }
            }
            return cell;
        }

        @Override
        public String getToolTipText(MouseEvent event) {
            Order order = model.shownAt(this, rowAtPoint(event.getPoint()));
            return order != null && order.isYours() ? "Your order, placed by " + order.owner()
                    : super.getToolTipText(event);
        }
    }
}
