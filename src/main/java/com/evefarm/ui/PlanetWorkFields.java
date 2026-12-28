package com.evefarm.ui;

import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetTier;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlanService;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import java.util.List;

final class PlanetWorkFields {

    static final int MOST_DAYS = 14;

    private final PlanetPlanService planetPlanService;
    private final Planning planning;
    private final JButton charactersButton = new JButton(" ", FontAwesome.menu("users"));
    private final JSpinner visitSpinner = Inputs.whole(new SpinnerNumberModel(1, 1, MOST_DAYS, 1));
    private final JLabel daysLabel = UiColors.mutedLabel("days");
    private final JComboBox<Start> startCombo = new JComboBox<>(Start.values());
    private final JButton extractionButton = new JButton("Extraction and Tax...");
    private Situation situation = Situation.NOTHING;
    private boolean filling;

    private enum Start {
        RAW("Raw resources", PlanetTier.RAW),
        P1("Bought P1", PlanetTier.P1),
        P2("Bought P2", PlanetTier.P2),
        P3("Bought P3", PlanetTier.P3);

        private final String label;
        private final PlanetTier tier;

        Start(String label, PlanetTier tier) {
            this.label = label;
            this.tier = tier;
        }

        static Start of(PlanetTier tier) {
            return tier == PlanetTier.P4 ? P3 : values()[tier.ordinal()];
        }

        @Override
        public String toString() {
            return label;
        }
    }

    PlanetWorkFields(TableServices tableServices, PlanetPlanService planetPlanService, Planning planning) {
        this.planetPlanService = planetPlanService;
        this.planning = planning;
        charactersButton.setToolTipText("Choose which of your characters build the colonies, and whether the "
                + "colonies you have can be replaced");
        charactersButton.addActionListener(e -> new PlanetCharactersDialog(
                SwingUtilities.getWindowAncestor(charactersButton), tableServices, situation, planning)
                .setVisible(true));
        visitSpinner.setToolTipText("How often you restart the extractors and empty the colonies. Long programs "
                + "extract less an hour, and more storage has to fit");
        visitSpinner.addChangeListener(e -> changed());
        ComboSizing.options(startCombo);
        startCombo.setToolTipText("Extract everything yourself, or buy the products of a tier and only turn them into "
                + "what you make");
        startCombo.addActionListener(e -> changed());
        extractionButton.setToolTipText("How much an extractor head brings where you are, and what the owners of the "
                + "customs offices ask");
        extractionButton.addActionListener(e -> new PlanetExtractionDialog(
                SwingUtilities.getWindowAncestor(extractionButton), situation, planning).setVisible(true));
    }

    List<JComponent> parts() {
        return List.of(WrapFlowLayout.group(charactersButton),
                WrapFlowLayout.group(UiColors.mutedLabel("Visit every"), visitSpinner, daysLabel),
                WrapFlowLayout.group(UiColors.mutedLabel("Start from"), startCombo),
                WrapFlowLayout.group(extractionButton));
    }

    void show(Situation newSituation, PlanetPlanSetup setup) {
        situation = newSituation;
        filling = true;
        try {
            charactersButton.setText(describe(planetPlanService.colonists(situation, setup)));
            visitSpinner.setValue(Math.clamp(setup.visitDays(), 1, MOST_DAYS));
            daysLabel.setText(setup.visitDays() == 1 ? "day" : "days");
            startCombo.setSelectedItem(Start.of(setup.startFrom()));
        } finally {
            filling = false;
        }
    }

    static String describe(List<Colonist> colonists) {
        long added = colonists.stream().filter(Colonist::isExtra).count();
        long own = colonists.size() - added;
        int free = colonists.stream().mapToInt(Colonist::freeColonies).sum();
        String who = own == 0 ? PlanetText.counted(added, "new character", "new characters")
                : PlanetText.characters(own) + (added == 0 ? "" : " and " + added + " new");
        return who + ", " + PlanetText.colonies(free);
    }

    private void changed() {
        if (!filling) {
            planning.change(setup -> setup.worked(((Start) startCombo.getSelectedItem()).tier,
                    ((Number) visitSpinner.getValue()).intValue(), setup.ownersTax()));
        }
    }
}
