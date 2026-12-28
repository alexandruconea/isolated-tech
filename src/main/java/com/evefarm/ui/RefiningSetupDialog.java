package com.evefarm.ui;

import com.evefarm.model.EveCharacter;
import com.evefarm.model.Refinery;
import com.evefarm.model.Refinery.Implant;
import com.evefarm.model.Refinery.Location;
import com.evefarm.model.Refinery.Rig;
import com.evefarm.model.RefiningSetup;
import com.evefarm.service.CharacterService;
import com.evefarm.service.Refining;
import com.evefarm.service.RefiningGroup;
import com.evefarm.service.RefiningService;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;

final class RefiningSetupDialog extends JDialog {

    private static final String ALL_AT_FIVE = "All skills at V";
    private static final int INDENT = 24;
    private static final int FIELD_WIDTH = 210;

    private final transient CharacterService characterService;
    private final transient RefiningService refiningService;
    private final transient Runnable onSaved;
    private final JRadioButton fixedRadio = new JRadioButton("One yield for everything");
    private final JRadioButton workedOutRadio = new JRadioButton("Worked out from skills and structure");
    private final JSpinner yieldSpinner = percent(RefiningSetup.BEST_YIELD);
    private final JSpinner gasYieldSpinner = percent(RefiningSetup.BEST_GAS_YIELD);
    private final CharacterCombo characterCombo;
    private final JComboBox<Implant> implantCombo = new JComboBox<>(Implant.values());
    private final JComboBox<Refinery> refineryCombo = new JComboBox<>(Refinery.values());
    private final JComboBox<Location> locationCombo = new JComboBox<>(Location.values());
    private final JComboBox<Rig> oreRigCombo = new JComboBox<>(Rig.values());
    private final JComboBox<Rig> iceRigCombo = new JComboBox<>(Rig.values());
    private final JComboBox<Rig> moonRigCombo = new JComboBox<>(Rig.values());
    private final JSpinner taxSpinner = percent(0);
    private final List<JComponent> fixedParts = new ArrayList<>();
    private final List<JComponent> workedOutParts = new ArrayList<>();
    private final YieldsPreview preview = new YieldsPreview();
    private boolean filling;

    RefiningSetupDialog(Window owner, CharacterService characterService, RefiningService refiningService,
                        Runnable onSaved) {
        super(owner, "Refining Yield", ModalityType.APPLICATION_MODAL);
        this.characterService = characterService;
        this.refiningService = refiningService;
        this.onSaved = onSaved;
        this.characterCombo = new CharacterCombo(characterService, List.of(ALL_AT_FIVE));
        fill(refiningService.setup());
        buildUi();
        listen();
        changed();
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    private static JSpinner percent(double share) {
        return Inputs.decimal(new SpinnerNumberModel(share * 100, 0.0, 100.0, 0.1));
    }

    private static double shareOf(JSpinner spinner) {
        return ((Number) spinner.getValue()).doubleValue() / 100;
    }

    private void fill(RefiningSetup setup) {
        filling = true;
        try {
            (setup.workedOut() ? workedOutRadio : fixedRadio).setSelected(true);
            yieldSpinner.setValue(setup.fixedYield() * 100);
            gasYieldSpinner.setValue(setup.fixedGasYield() * 100);
            characterCombo.reload(setup.characterId() == null ? ALL_AT_FIVE
                    : characterService.listCharacters().stream()
                    .filter(character -> character.characterId() == setup.characterId())
                    .map(EveCharacter::characterName).findFirst().orElse(ALL_AT_FIVE));
            implantCombo.setSelectedItem(setup.implant());
            refineryCombo.setSelectedItem(setup.refinery());
            locationCombo.setSelectedItem(setup.location());
            oreRigCombo.setSelectedItem(setup.oreRig());
            iceRigCombo.setSelectedItem(setup.iceRig());
            moonRigCombo.setSelectedItem(setup.moonRig());
            taxSpinner.setValue(setup.tax() * 100);
        } finally {
            filling = false;
        }
    }

    private void buildUi() {
        ButtonGroup ways = new ButtonGroup();
        ways.add(fixedRadio);
        ways.add(workedOutRadio);
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        int row = 0;
        wide(form, fixedRadio, row++, 0);
        field(form, row++, "Ore, ice and moon ore (%)", yieldSpinner, fixedParts);
        field(form, row++, "Gas, decompressed (%)", gasYieldSpinner, fixedParts);
        wide(form, workedOutRadio, row++, 10);
        field(form, row++, "Skills of", characterCombo, workedOutParts);
        field(form, row++, "Implant", implantCombo, workedOutParts);
        field(form, row++, "Refined in", refineryCombo, workedOutParts);
        field(form, row++, "In", locationCombo, workedOutParts);
        field(form, row++, "Rig for ore", oreRigCombo, workedOutParts);
        field(form, row++, "Rig for ice", iceRigCombo, workedOutParts);
        field(form, row++, "Rig for moon ore", moonRigCombo, workedOutParts);
        JLabel both = Titles.section("Either way");
        wide(form, both, row++, 12);
        field(form, row, "Refinery's tax (%)", taxSpinner, new ArrayList<>());

        implantCombo.setToolTipText("Zainou 'Beancounter' Reprocessing. Choosing a character fills in the one they "
                + "have, in their head or in a jump clone");
        locationCombo.setToolTipText("The rigs of a structure give more in low-sec, and most in null-sec and "
                + "wormholes");
        taxSpinner.setToolTipText("What the station or the structure keeps. An NPC station asks 5%, less with good "
                + "standing");

        JPanel right = new JPanel(new BorderLayout(0, 8));
        right.setOpaque(false);
        right.add(Titles.section("What you get"), BorderLayout.NORTH);
        right.add(preview, BorderLayout.CENTER);
        JPanel content = new JPanel(new BorderLayout(28, 0));
        content.add(form, BorderLayout.CENTER);
        content.add(right, BorderLayout.EAST);
        content.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 8));
        Dialogs.fill(this, content, Dialogs.confirming(this, Dialogs.save(this::save), Dialogs.cancel(this)));
    }

    private static void wide(JPanel form, JComponent part, int row, int gapAbove) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(gapAbove, 0, 4, 0);
        form.add(part, c);
    }

    private static void field(JPanel form, int row, String name, JComponent input, List<JComponent> parts) {
        JLabel label = new JLabel(name);
        label.setLabelFor(input);
        ComboSizing.fix(input, FIELD_WIDTH);
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(3, INDENT, 3, 14);
        form.add(label, c);
        c.gridx = 1;
        c.weightx = 1;
        c.insets = new Insets(3, 0, 3, 0);
        form.add(input, c);
        parts.add(label);
        parts.add(input);
    }

    private void listen() {
        for (JRadioButton radio : List.of(fixedRadio, workedOutRadio)) {
            radio.addActionListener(e -> changed());
        }
        for (JSpinner spinner : List.of(yieldSpinner, gasYieldSpinner, taxSpinner)) {
            spinner.addChangeListener(e -> changed());
        }
        for (JComboBox<?> combo : List.of(implantCombo, refineryCombo, locationCombo, oreRigCombo, iceRigCombo,
                moonRigCombo)) {
            combo.addActionListener(e -> changed());
        }
        characterCombo.addActionListener(e -> {
            Long characterId = characterId();
            implantCombo.setSelectedItem(characterId == null ? Implant.RX_804
                    : refiningService.implant(characterId));
            changed();
        });
    }

    private Long characterId() {
        EveCharacter character = characterCombo.selectedCharacter();
        return character == null ? null : character.characterId();
    }

    private void changed() {
        if (filling) {
            return;
        }
        boolean workedOut = workedOutRadio.isSelected();
        boolean rigs = workedOut && refinery().isStructure();
        fixedParts.forEach(part -> part.setEnabled(!workedOut));
        workedOutParts.forEach(part -> part.setEnabled(workedOut));
        for (JComboBox<?> combo : List.of(locationCombo, oreRigCombo, iceRigCombo, moonRigCombo)) {
            combo.setEnabled(rigs);
        }
        preview.show(refiningService.refining(setup()));
    }

    private Refinery refinery() {
        return (Refinery) refineryCombo.getSelectedItem();
    }

    private RefiningSetup setup() {
        return new RefiningSetup(workedOutRadio.isSelected(), shareOf(yieldSpinner), shareOf(gasYieldSpinner),
                characterId(), (Implant) implantCombo.getSelectedItem(), refinery(),
                (Location) locationCombo.getSelectedItem(), (Rig) oreRigCombo.getSelectedItem(),
                (Rig) iceRigCombo.getSelectedItem(), (Rig) moonRigCombo.getSelectedItem(), shareOf(taxSpinner));
    }

    private void save() {
        refiningService.save(setup());
        dispose();
        onSaved.run();
    }

    private static final class YieldsPreview extends JPanel {

        YieldsPreview() {
            super(new GridBagLayout());
            setOpaque(false);
        }

        void show(Refining refining) {
            removeAll();
            GridBagConstraints c = new GridBagConstraints();
            c.gridy = 0;
            for (RefiningGroup group : RefiningGroup.values()) {
                JLabel name = UiColors.mutedLabel(group.toString());
                name.setToolTipText(group.ores());
                JLabel yield = new JLabel(OreValuesTableModel.percent(group.yieldIn(refining)));
                c.gridx = 0;
                c.weightx = 1;
                c.anchor = GridBagConstraints.WEST;
                c.insets = new Insets(2, 0, 2, 18);
                add(name, c);
                c.gridx = 1;
                c.weightx = 0;
                c.anchor = GridBagConstraints.EAST;
                c.insets = new Insets(2, 0, 2, 0);
                add(yield, c);
                c.gridy++;
            }
            c.weighty = 1;
            add(new JLabel(), c);
            revalidate();
            repaint();
        }
    }
}
