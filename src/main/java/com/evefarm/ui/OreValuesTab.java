package com.evefarm.ui;

import com.evefarm.model.MarketPrice;
import com.evefarm.model.OreKind;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.Clicks;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

final class OreValuesTab extends JPanel {

    private final OreKind kind;
    private final OreValuesTableModel model;
    private final PriceStrip strip;
    private final transient DataTablePanelSupport<OreValueLine> support;

    OreValuesTab(TableServices tableServices, OreKind kind, Supplier<List<OreValueLine>> lines,
                 IntConsumer openHistory) {
        super(new BorderLayout());
        this.kind = kind;
        model = new OreValuesTableModel(kind);
        strip = new PriceStrip(tableServices.icons(), openHistory);
        JTable table = new Lines();
        JPanel filterBarContainer = new JPanel();
        JLabel countLabel = new JLabel(" ");
        JPanel body = new JPanel();
        FilteredTable.layOut(body, filterBarContainer, new JScrollPane(table), countLabel);
        support = new DataTablePanelSupport<>(tableServices, "oreValues." + kind.name(), model, table,
                filterBarContainer, countLabel, noun(kind), lines);
        support.setEmptyText("Reading the ores and their prices...");
        support.init();
        OreFoundCells.install(table);
        Clicks.twice(table, point -> model.shownAt(table, table.rowAtPoint(point)),
                line -> openHistory.accept(line.row().ore().typeId()));
        if (kind != OreKind.GAS) {
            add(strip, BorderLayout.NORTH);
        }
        add(body, BorderLayout.CENTER);
    }

    OreKind kind() {
        return kind;
    }

    void reload(Prices prices, MarketPrice price, String emptyText) {
        strip.show(OreValuesTableModel.materials(kind), prices, price);
        support.setEmptyText(emptyText);
        support.reload();
    }

    private static String noun(OreKind kind) {
        return switch (kind) {
            case ORE -> "ores";
            case ICE -> "kinds of ice";
            case MOON -> "moon ores";
            case GAS -> "gases";
        };
    }

    private final class Lines extends WideTable {

        @Override
        public String getToolTipText(MouseEvent event) {
            int column = columnAtPoint(event.getPoint());
            OreValueLine line = model.shownAt(this, rowAtPoint(event.getPoint()));
            String text = line == null || column < 0 ? null
                    : explain(line, getColumnModel().getColumn(column).getIdentifier());
            return text == null || text.isEmpty() ? super.getToolTipText(event) : text;
        }

        private String explain(OreValueLine line, Object column) {
            return OreValuesTableModel.ORE.equals(column) ? OreValuesTableModel.about(line.row().ore())
                    : OreValuesTableModel.REFINES_INTO.equals(column)
                    || OreValuesTableModel.REFINED.equals(column) && line.row().refined().doubt() == null
                    ? MiningTableModel.refinedIntoToolTip(line.materials()) : null;
        }
    }
}
