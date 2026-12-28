package com.evefarm.ui;

import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetTier;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.PlanetChains;
import com.evefarm.ui.base.ComboFilter;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.Component;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

final class PlanetProductField {

    private static final String NONE = "Choose a product...";
    private static final int WIDTH = 230;
    private static final int AMOUNT_WIDTH = 80;
    private static final double USUAL_AMOUNT = 100;
    private static final double MOST = 10_000_000;

    private final ItemIconService icons;
    private final Chosen onChosen;
    private final JComboBox<Object> combo = new JComboBox<>(new Object[]{NONE});
    private final JCheckBox onlyBox = new JCheckBox("Only");
    private final JSpinner amountSpinner = new JSpinner(new SpinnerNumberModel(USUAL_AMOUNT, 1.0, MOST, 10.0));
    private PlanetChains chains;
    private boolean filling;

    interface Chosen {

        void choose(Integer typeId, Double perDay);
    }

    PlanetProductField(ItemIconService icons, Chosen onChosen) {
        this.icons = icons;
        this.onChosen = onChosen;
        combo.setRenderer(new Product());
        combo.setToolTipText("What your colonies are going to make");
        ComboSizing.fix(combo, WIDTH);
        ComboFilter.install(combo);
        combo.addActionListener(e -> changed());
        onlyBox.setToolTipText("Plan for this many a day, to see how many colonies and characters it takes. Otherwise "
                + "the plan makes as much as your characters can");
        onlyBox.addActionListener(e -> changed());
        Inputs.amount(amountSpinner, "");
        ComboSizing.fix(amountSpinner, AMOUNT_WIDTH);
        amountSpinner.addChangeListener(e -> changed());
    }

    List<JComponent> parts() {
        return List.of(WrapFlowLayout.group(UiColors.mutedLabel("Make"), combo),
                WrapFlowLayout.group(onlyBox, amountSpinner, UiColors.mutedLabel("a day")));
    }

    void show(PlanetChains newChains, Integer typeId, Double perDay) {
        filling = true;
        try {
            if (chains != newChains) {
                chains = newChains;
                combo.removeAllItems();
                combo.addItem(NONE);
                Arrays.stream(PlanetTier.values()).filter(tier -> tier != PlanetTier.RAW)
                        .flatMap(tier -> chains.items(tier).stream()).forEach(combo::addItem);
                ComboSizing.fix(combo, WIDTH);
            }
            combo.setSelectedIndex(Math.max(0, IntStream.range(0, combo.getItemCount())
                    .filter(i -> combo.getItemAt(i) instanceof PlanetItem item && Objects.equals(item.typeId(), typeId))
                    .findFirst().orElse(0)));
            onlyBox.setSelected(perDay != null);
            amountSpinner.setEnabled(perDay != null);
            if (perDay != null) {
                amountSpinner.setValue(Math.clamp(perDay, 1, MOST));
            }
        } finally {
            filling = false;
        }
    }

    private void changed() {
        if (!filling) {
            amountSpinner.setEnabled(onlyBox.isSelected());
            onChosen.choose(combo.getSelectedItem() instanceof PlanetItem item ? item.typeId() : null,
                    onlyBox.isSelected() ? ((Number) amountSpinner.getValue()).doubleValue() : null);
        }
    }

    private final class Product extends DefaultListCellRenderer {

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected,
                                                      boolean focused) {
            JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focused);
            if (value instanceof PlanetItem item) {
                label.setText(item.name() + "  ·  " + chains.tier(item.typeId()));
                label.setIcon(icons.liveImage(EveImage.item(item.typeId()), ItemIconService.RENDER_SIZE));
            }
            return label;
        }
    }
}
