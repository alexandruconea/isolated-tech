package com.evefarm.ui;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.service.PlanetPlanService.Extraction;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Layouts;

import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.awt.Window;
import java.util.EnumMap;
import java.util.Map;

final class PlanetExtractionDialog extends JDialog {

    private static final int FIELD_WIDTH = 130;
    private static final double MOST = 100_000;

    private final transient Situation situation;
    private final transient Planning planning;
    private final Map<Space, JSpinner> spinners = new EnumMap<>(Space.class);
    private final JSpinner taxSpinner;

    PlanetExtractionDialog(Window owner, Situation situation, Planning planning) {
        super(owner, "Extraction and Tax", ModalityType.APPLICATION_MODAL);
        this.situation = situation;
        this.planning = planning;
        PlanetPlanSetup setup = planning.setup();
        taxSpinner = Inputs.decimal(new SpinnerNumberModel(setup.ownersTax() * 100, 0.0, 100.0, 1.0));

        JPanel form = new JPanel(Layouts.gridBag());
        int row = 0;
        wide(form, row++, Titles.section("Units an extractor head brings in an hour, with a program of one day"), 0);
        for (Space space : Space.values()) {
            JSpinner spinner = new JSpinner(new SpinnerNumberModel(
                    Math.clamp(situation.perHead(space, setup), 1.0, MOST), 1.0, MOST, 100.0));
            Inputs.amount(spinner, "units/h");
            spinners.put(space, spinner);
            Extraction usual = situation.extraction(space);
            field(form, row++, space.toString(), spinner, UiColors.mutedLabel(describe(usual)));
        }
        wide(form, row++, Titles.section("Customs offices"), 12);
        field(form, row, "Owner's tax (%)", taxSpinner, UiColors.mutedLabel("NPC tax in high-sec is added to it"));
        taxSpinner.setToolTipText("What the corporations that own the customs offices ask for what you bring and "
                + "take");
        Dialogs.fill(this, form, Dialogs.confirming(this, Dialogs.save(this::save), Dialogs.cancel(this)));
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    static String describe(Extraction extraction) {
        String units = PlanetText.units(Math.round(extraction.perHead()));
        return extraction.isMeasured() ? units + " measured from "
                + PlanetText.counted(extraction.extractors(), "extractor of yours", "extractors of yours")
                : units + " is a guess, as you have no extractors there";
    }

    private static void wide(JPanel form, int row, JComponent part, int gapAbove) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.gridwidth = 3;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(gapAbove, 0, 6, 0);
        form.add(part, c);
    }

    private static void field(JPanel form, int row, String name, JSpinner input, JLabel note) {
        JLabel label = new JLabel(name);
        label.setLabelFor(input);
        ComboSizing.fix(input, FIELD_WIDTH);
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(3, 0, 3, 14);
        form.add(label, c);
        form.add(input, c);
        c.weightx = 1;
        c.insets = new Insets(3, 0, 3, 0);
        form.add(note, c);
    }

    private static double number(JSpinner spinner) {
        return ((Number) spinner.getValue()).doubleValue();
    }

    private void save() {
        dispose();
        planning.change(setup -> {
            PlanetPlanSetup changed = setup.worked(setup.startFrom(), setup.visitDays(), number(taxSpinner) / 100);
            for (Map.Entry<Space, JSpinner> entry : spinners.entrySet()) {
                double units = number(entry.getValue());
                boolean usual = Math.round(units) == Math.round(situation.extraction(entry.getKey()).perHead());
                changed = changed.extracting(entry.getKey(), usual ? null : units);
            }
            return changed;
        });
    }
}
