package com.evefarm.ui;

import com.evefarm.model.NpcCorporationRow;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.ui.base.ComboFilter;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Layouts;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.awt.Window;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.ObjDoubleConsumer;

final class LpTargetDialog extends JDialog {

    private static final double HIGHEST = 1_000_000_000;
    private static final double STEP = 50;
    private static final int LOGO_GAP = 8;
    private static final String HELP = "Offers at or above this are shown in green in the ISK/LP columns; offers below "
            + "it are shown in red. Set it to 0 to turn the coloring off and to value the LP at nothing";

    private final JPanel form = new JPanel(Layouts.gridBag());
    private final GridBagConstraints place = new GridBagConstraints();
    private final JSpinner targetSpinner;

    private LpTargetDialog(Window owner, double iskPerLp) {
        super(owner, "Set ISK/LP Target", ModalityType.APPLICATION_MODAL);
        targetSpinner = new JSpinner(new SpinnerNumberModel(Math.clamp(iskPerLp, 0, HIGHEST), 0, HIGHEST, STEP));
        Inputs.amount(targetSpinner, "ISK/LP");
        targetSpinner.setToolTipText(HELP);
        place.anchor = GridBagConstraints.WEST;
        place.gridy = 0;
    }

    static LpTargetDialog forCorporation(Window owner, ItemIconService icons, NpcCorporationRow corporation,
                                         double iskPerLp, String note, DoubleConsumer onSave) {
        LpTargetDialog dialog = new LpTargetDialog(owner, iskPerLp);
        JLabel name = headline(corporation.corporationName());
        name.setIcon(icons.liveImage(EveImage.logo(corporation.corporationId()), ItemIconService.RENDER_SIZE));
        name.setIconTextGap(LOGO_GAP);
        dialog.addWide(name);
        dialog.finish(note, onSave);
        return dialog;
    }

    static LpTargetDialog forTheOthers(Window owner, double iskPerLp, DoubleConsumer onSave) {
        LpTargetDialog dialog = new LpTargetDialog(owner, iskPerLp);
        dialog.addWide(headline("Every other corporation"));
        dialog.finish("The target of the corporations without one of their own.", onSave);
        return dialog;
    }

    static LpTargetDialog forNewOne(Window owner, List<NpcCorporationRow> corporations, long selectedId,
                                    double iskPerLp, ObjDoubleConsumer<NpcCorporationRow> onSave) {
        LpTargetDialog dialog = new LpTargetDialog(owner, iskPerLp);
        JComboBox<String> combo = new JComboBox<>();
        for (NpcCorporationRow corporation : corporations) {
            combo.addItem(corporation.corporationName());
            if (corporation.corporationId() == selectedId) {
                combo.setSelectedItem(corporation.corporationName());
            }
        }
        ComboSizing.names(combo);
        ComboFilter.install(combo);
        dialog.addRow("Corporation:", combo, "The corporation the target is for");
        dialog.finish(null, target -> corporations.stream()
                .filter(corporation -> corporation.corporationName().equals(combo.getSelectedItem()))
                .findFirst()
                .ifPresent(corporation -> onSave.accept(corporation, target)));
        return dialog;
    }

    private static JLabel headline(String text) {
        JLabel label = new JLabel(text);
        label.putClientProperty("html.disable", Boolean.TRUE);
        return Titles.headline(label);
    }

    private void addWide(JComponent component) {
        place.gridx = 0;
        place.gridwidth = 2;
        place.insets = new Insets(3, 0, 3, 0);
        form.add(component, place);
        place.gridwidth = 1;
        place.gridy++;
    }

    private void addRow(String label, JComponent field, String toolTip) {
        JLabel name = new JLabel(label);
        name.setToolTipText(toolTip);
        field.setToolTipText(toolTip);
        place.gridx = 0;
        place.insets = new Insets(3, 0, 3, 10);
        form.add(name, place);
        place.gridx = 1;
        place.weightx = 1;
        place.fill = GridBagConstraints.HORIZONTAL;
        place.insets = new Insets(3, 0, 3, 0);
        form.add(field, place);
        place.weightx = 0;
        place.fill = GridBagConstraints.NONE;
        place.gridy++;
    }

    private void finish(String note, DoubleConsumer onSave) {
        addRow("Target ISK/LP:", targetSpinner, HELP);
        if (note != null) {
            addWide(UiColors.mutedLabel(note));
        }
        Dialogs.fill(this, form, Dialogs.confirming(this, Dialogs.save(() -> {
            dispose();
            onSave.accept(((Number) targetSpinner.getValue()).doubleValue());
        }), Dialogs.cancel(this)));
        pack();
        setLocationRelativeTo(getOwner());
    }
}
