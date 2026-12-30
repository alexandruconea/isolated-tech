package com.evefarm.ui;

import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.service.TradeHubService;
import com.evefarm.service.TradeHubService.Row;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.column.ColumnCopySupport;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

final class MarketHubsPane extends JPanel {

    private final transient TradeHubService tradeHubService;
    private final HubPricesTableModel model = new HubPricesTableModel();
    private final JTable table = new Hubs();
    private final transient EmptyHint hint;
    private final JLabel advice = new ClippedLabel();
    private final AtomicInteger generation = new AtomicInteger();
    private Integer shown;

    MarketHubsPane(TradeHubService tradeHubService, TableColumnStateDao columns, Consumer<MarketPlace> open) {
        super(Layouts.border(0, 4));
        this.tradeHubService = tradeHubService;
        SortableTables.withColumnChooser(table, model, "marketHubs", columns);
        ColumnCopySupport.install(table, model);
        hint = EmptyHint.in(table);
        table.setToolTipText("Double-click a trade hub to see its orders");
        Clicks.twice(table, point -> model.shownAt(table, table.rowAtPoint(point)),
                row -> open.accept(MarketPlace.of(row.hub())));
        advice.setBorder(Borders.empty(6, 6, 2, 6));
        add(advice, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    void show(Item item) {
        if (MarketPlace.isSoldEverywhere(item.typeId())) {
            clear(item.name() + " has one market for all of New Eden, not one in each trade hub.");
            return;
        }
        boolean another = !Integer.valueOf(item.typeId()).equals(shown);
        shown = item.typeId();
        if (another) {
            say(List.of(), "Reading the markets of Jita, Amarr, Dodixie, Hek and Rens...");
        }
        BackgroundLoader.load(generation, () -> TradeHubService.rows(tradeHubService.markets(item.typeId(), null)),
                rows -> {
                    if (!rows.equals(model.rows())) {
                        say(rows, "");
                    }
                }, "the trade hubs",
                failure -> clear("Couldn't read the trade hubs - see the log."));
    }

    private void clear(String reason) {
        generation.incrementAndGet();
        shown = null;
        say(List.of(), reason);
    }

    private void say(List<Row> rows, String whenEmpty) {
        hint.say(whenEmpty);
        advice.setText(rows.isEmpty() ? " " : HubPricesTableModel.advice(rows));
        model.setRows(rows);
        TableStyler.packColumns(table);
    }

    private final class Hubs extends JTable {

        @Override
        public Component prepareRenderer(TableCellRenderer renderer, int row, int column) {
            Component cell = super.prepareRenderer(renderer, row, column);
            cell.setFont(isBest(model.shownAt(this, row), getColumnModel().getColumn(column).getIdentifier())
                    ? getFont().deriveFont(Font.BOLD) : getFont());
            return cell;
        }

        private boolean isBest(Row hub, Object column) {
            return HubPricesTableModel.LOWEST_SELL.equals(column)
                    && HubPricesTableModel.cheapest(model.rows()).filter(hub::equals).isPresent()
                    || HubPricesTableModel.HIGHEST_BUY.equals(column)
                    && HubPricesTableModel.bestBuyer(model.rows()).filter(hub::equals).isPresent();
        }
    }
}
