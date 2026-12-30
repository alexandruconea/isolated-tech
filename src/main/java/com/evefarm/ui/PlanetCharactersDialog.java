package com.evefarm.ui;

import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Sizes;

import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.Window;

final class PlanetCharactersDialog extends JDialog {

    private static final int MOST_NEW = 50;

    private final transient Planning planning;
    private final PlanetCharactersTableModel model;
    private final JCheckBox startOverBox = new JCheckBox("Count the colonies I have as free, to build everything anew");
    private final JSpinner newSpinner = Inputs.whole(new SpinnerNumberModel(0, 0, MOST_NEW, 1));

    PlanetCharactersDialog(Window owner, TableServices tableServices, Situation situation, Planning planning) {
        super(owner, "Characters for Colonies", ModalityType.APPLICATION_MODAL);
        this.planning = planning;
        PlanetPlanSetup setup = planning.setup();
        model = new PlanetCharactersTableModel(situation.candidates(), setup.leftOutCharacters());
        startOverBox.setSelected(setup.startOver());
        startOverBox.setToolTipText("Otherwise the plan only uses the colonies your characters can still add");
        newSpinner.setValue(Math.clamp(setup.extraCharacters(), 0, MOST_NEW));
        newSpinner.setToolTipText("See what more characters would bring. They count as having every planetary skill "
                + "at V");

        JTable table = new JTable();
        SortableTables.withWidths(table, model, "planetCharacters", tableServices.columns());
        EveEntityCells.install(table, tableServices.icons());
        EmptyHint.in(table, "You have no characters yet.\nThe plan is for a new one.");
        TableStyler.packColumns(table);
        JScrollPane scroll = new JScrollPane(table);
        Sizes.prefer(scroll, 780, 260);
        JPanel choices = new JPanel(Layouts.border(0, 6));
        choices.add(startOverBox, BorderLayout.NORTH);
        choices.add(Rows.of(8, new JLabel("New characters to plan with"), newSpinner),
                BorderLayout.SOUTH);
        JPanel content = new JPanel(Layouts.border(0, 10));
        content.add(scroll, BorderLayout.CENTER);
        content.add(choices, BorderLayout.SOUTH);
        Dialogs.fill(this, content, Dialogs.confirming(this, Dialogs.save(this::save), Dialogs.cancel(this)));
        pack();
        setLocationRelativeTo(owner);
    }

    private void save() {
        dispose();
        planning.change(setup -> setup.with(model.leftOut(), ((Number) newSpinner.getValue()).intValue(),
                startOverBox.isSelected()));
    }
}
