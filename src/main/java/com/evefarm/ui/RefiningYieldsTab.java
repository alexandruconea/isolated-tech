package com.evefarm.ui;

import com.evefarm.model.Refinery;
import com.evefarm.model.RefiningSetup;
import com.evefarm.service.RefiningService;
import com.evefarm.service.RefiningService.Refiner;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.UiColors;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.util.List;
import java.util.Locale;

final class RefiningYieldsTab extends JPanel {

    private final transient RefiningService refiningService;
    private final transient DataTablePanelSupport<Refiner> support;
    private final JLabel refinery = new ClippedLabel();

    RefiningYieldsTab(TableServices tableServices, RefiningService refiningService) {
        super(new BorderLayout());
        this.refiningService = refiningService;
        JTable table = new WideTable();
        JPanel filterBarContainer = new JPanel();
        JLabel countLabel = new JLabel(" ");
        JPanel body = new JPanel();
        FilteredTable.layOut(body, filterBarContainer, new JScrollPane(table), countLabel);
        support = new DataTablePanelSupport<>(tableServices, "refiningYields", new RefiningYieldsTableModel(), table,
                filterBarContainer, countLabel, "characters", this::rows);
        support.setEmptyText("Your characters' skills show up here once you run Update > Skills.");
        support.init();
        refinery.setForeground(UiColors.muted());
        refinery.setBorder(BorderFactory.createEmptyBorder(8, 8, 2, 8));
        add(refinery, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);
        reload();
    }

    private List<Refiner> rows() {
        return refiningService.refiners(refiningService.setup());
    }

    void reload() {
        refinery.setText(describe(refiningService.setup()));
        support.reload();
    }

    static String describe(RefiningSetup setup) {
        Refinery refinery = setup.refinery();
        String where = refinery.isStructure() ? refinery + ", " + setup.location().toString().toLowerCase(Locale.ROOT)
                + ", with rigs: " + setup.oreRig() + " for ore, " + setup.iceRig() + " for ice and " + setup.moonRig()
                + " for moon ore" : refinery.toString();
        return "What each character gets with their own skills and implant. Refined in: " + where
                + ". Change it with the Refining button.";
    }
}
