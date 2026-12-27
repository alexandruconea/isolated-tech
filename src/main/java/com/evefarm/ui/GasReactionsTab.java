package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.model.MarketPlace;
import com.evefarm.service.GasReactionService;
import com.evefarm.service.GasReactionService.Row;
import com.evefarm.service.GasReactionService.Site;
import com.evefarm.service.OreValues.Terms;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.UiColors;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

final class GasReactionsTab extends JPanel {

    private final transient OreMarket market;
    private final transient Function<OreMarket.Loaded, Terms> terms;
    private final transient DataTablePanelSupport<Row> support;
    private final JLabel site = new ClippedLabel();
    private volatile transient OreMarket.Loaded loaded = OreMarket.Loaded.NOTHING;
    private transient MarketPlace asked;

    GasReactionsTab(AppContext appContext, Function<OreMarket.Loaded, Terms> terms, Consumer<String> say,
                    IntConsumer openHistory) {
        super(new BorderLayout());
        this.terms = terms;
        market = OreMarket.ofGasReactions(appContext, this::show, say);
        GasReactionsTableModel model = new GasReactionsTableModel();
        JTable table = new WideTable();
        JPanel filterBarContainer = new JPanel();
        JLabel countLabel = new JLabel(" ");
        JPanel body = new JPanel();
        FilteredTable.layOut(body, filterBarContainer, new JScrollPane(table), countLabel);
        support = new DataTablePanelSupport<>(appContext.tableServices, "gasReactions", model, table,
                filterBarContainer, countLabel, "reactions", this::rows);
        support.setEmptyText("Reading the reactions and their prices...");
        support.init();
        Clicks.twice(table, point -> model.shownAt(table, table.rowAtPoint(point)),
                row -> openHistory.accept(row.productId()));
        site.setForeground(UiColors.muted());
        site.setBorder(BorderFactory.createEmptyBorder(8, 8, 2, 8));
        add(site, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);
    }

    void open(MarketPlace place) {
        if (!place.equals(asked)) {
            load(place, false);
        }
    }

    void load(MarketPlace place, boolean again) {
        asked = place;
        market.load(place, again);
    }

    void reload() {
        if (!loaded.isEmpty()) {
            support.reload();
        }
    }

    private void show(OreMarket.Loaded newlyLoaded) {
        loaded = newlyLoaded;
        site.setText(describe(newlyLoaded.reactions().site()));
        support.setEmptyText("The reactions couldn't be read from EVE's data - see the log.");
        support.reload();
    }

    static String describe(Site site) {
        return site.reacts() ? "The job fees are those of " + article(site.facility().structure().toString()) + " in "
                + site.system().name() + ", as set in Industry > Calculator."
                : "Reactions only run in low-sec and null-sec: choose your system in Industry > Calculator. Until "
                + "then the job fees count without its cost index.";
    }

    private static String article(String noun) {
        return ("AEIOU".indexOf(noun.charAt(0)) >= 0 ? "an " : "a ") + noun;
    }

    private List<Row> rows() {
        OreMarket.Loaded from = loaded;
        return GasReactionService.rows(from.reactions(), from.catalog(), from.prices(), from.refining(),
                terms.apply(from));
    }
}
