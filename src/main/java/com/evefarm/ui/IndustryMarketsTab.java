package com.evefarm.ui;

import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.service.IndustryService;
import com.evefarm.service.RegionOrders;
import com.evefarm.service.TradeHubService;
import com.evefarm.ui.base.BackgroundLoader;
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
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

final class IndustryMarketsTab {

    private static final String MARKETS_KEY = "industryTradeHubs";

    private final TradeHubService tradeHubService;
    private final TradeHubTableModel marketsModel = new TradeHubTableModel();
    private final JTable marketsTable = new JTable(marketsModel) {
        @Override
        public Component prepareRenderer(TableCellRenderer renderer, int row, int column) {
            Component cell = super.prepareRenderer(renderer, row, column);
            boolean best = convertRowIndexToModel(row) == bestMarket;
            cell.setFont(best ? getFont().deriveFont(Font.BOLD) : getFont());
            return cell;
        }
    };
    private final JLabel advice = new JLabel(" ");
    private final JPanel panel = new JPanel(Layouts.border(0, 4));
    private final AtomicInteger generation = new AtomicInteger();

    private IndustryService.Result result;
    private IndustryService.Option option;
    private List<TradeHubService.Market> markets = List.of();
    private String marketsFor;
    private Instant marketsRead = Instant.EPOCH;
    private int bestMarket = -1;

    IndustryMarketsTab(TradeHubService tradeHubService, TableColumnStateDao tableColumnStateDao) {
        this.tradeHubService = tradeHubService;
        SortableTables.withColumnChooser(marketsTable, marketsModel, MARKETS_KEY, tableColumnStateDao);
        ColumnCopySupport.install(marketsTable, marketsModel);
        advice.setBorder(Borders.empty(4, 8, 2, 8));
        advice.putClientProperty("html.disable", Boolean.TRUE);
        panel.add(advice, BorderLayout.NORTH);
        panel.add(new JScrollPane(marketsTable), BorderLayout.CENTER);
    }

    JPanel panel() {
        return panel;
    }

    void use(IndustryService.Result calculated, IndustryService.Option chosen) {
        result = calculated;
        option = chosen;
    }

    void load() {
        if (result == null) {
            advice.setText("Choose a blueprint to see where its product sells best.");
            return;
        }
        int typeId = result.productId();
        Long systemId = systemId();
        String key = key();
        if (key.equals(marketsFor) && marketsRead.plus(RegionOrders.MAX_AGE).isAfter(Instant.now())) {
            show();
            return;
        }
        advice.setText("Reading the markets of Jita, Amarr, Dodixie, Hek and Rens...");
        BackgroundLoader.load(generation, () -> tradeHubService.markets(typeId, systemId), read -> {
            markets = read;
            marketsFor = key;
            marketsRead = Instant.now();
            show();
        }, "the trade hub markets",
                failure -> advice.setText("Couldn't read the markets of the trade hubs - see the log."));
    }

    private Long systemId() {
        return result.system() == null ? null : result.system().systemId();
    }

    private String key() {
        return result.productId() + ":" + systemId();
    }

    private void show() {
        if (!key().equals(marketsFor)) {
            return;
        }
        long units = option.manufacturing().units();
        List<TradeHubService.Row> rows = TradeHubService.rows(markets, units, option.totalCost(), result.hubFees());
        Optional<TradeHubService.Best> best = TradeHubService.best(rows);
        bestMarket = best.map(chosen -> rows.indexOf(chosen.row())).orElse(-1);
        marketsModel.setRows(rows);
        TableStyler.packColumns(marketsTable);
        advice.setText(TradeHubTableModel.advice(rows, best, units, result.productName()));
    }
}
