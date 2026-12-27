package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.SellingFees;
import com.evefarm.model.SolarSystem;
import com.evefarm.model.StructureRig;
import com.evefarm.model.TradeHub;
import com.evefarm.service.IndustryCalculator;
import com.evefarm.service.IndustryCalculator.Structure;
import com.evefarm.service.IndustryCatalogService;
import com.evefarm.service.IndustryService;
import com.evefarm.service.StructureRigs;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.InlineCompletion;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.util.Text;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

final class IndustryFacilityForm {

    private static final int SYSTEM_SUGGESTIONS = 12;
    private static final int RIG_BUTTON_WIDTH = 170;

    private final SettingsDao settings;
    private final Runnable onChange;
    private final JTextField systemField = new JTextField(12);
    private final JLabel systemLabel = new JLabel(" ");
    private final JComboBox<Structure> structureCombo =
            new JComboBox<>(Structure.BUILD_SITES.toArray(new Structure[0]));
    private final JButton rigsButton = new JButton("None fitted");
    private final JButton refineryButton = new JButton("Athanor, no rigs");
    private final Map<Structure, List<StructureRig>> fittedRigs = new EnumMap<>(Structure.class);
    private final JSpinner taxSpinner = percentSpinner(0);
    private final JLabel salesTaxLabel = new JLabel("-");
    private final JSpinner brokerSpinner = percentSpinner(1.5);
    private final JLabel sellerLabel = UiColors.mutedLabel(" ");
    private final JButton brokerResetButton = new JButton(Icons.REFRESH);
    private final JPanel section;

    private Structure refinery = Structure.ATHANOR;
    private IndustryService.Result result;
    private boolean brokerFeeTyped;
    private boolean loading;

    IndustryFacilityForm(SettingsDao settings, IndustryCatalogService industryCatalogService, Runnable onChange) {
        this.settings = settings;
        this.onChange = onChange;
        section = layOut();
        restore();
        updateStructureControls();
        taxSpinner.addChangeListener(e -> onChange.run());
        brokerSpinner.addChangeListener(e -> brokerFeeChanged());
        brokerResetButton.addActionListener(e -> {
            typeBrokerFee(false);
            onChange.run();
        });
        brokerResetButton.setVisible(brokerFeeTyped);
        structureCombo.addActionListener(e -> {
            updateStructureControls();
            onChange.run();
        });
        rigsButton.addActionListener(e -> chooseRigs());
        refineryButton.addActionListener(e -> chooseRefinery());
        SuggestionPopup.install(systemField, InlineCompletion.Use.KNOWN_NAME,
                text -> industryCatalogService.suggestSystems(text, SYSTEM_SUGGESTIONS),
                SolarSystem::name, IndustryFacilityForm::systemDetail);
        systemField.addActionListener(e -> onChange.run());
        systemField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                onChange.run();
            }
        });
    }

    JPanel section() {
        return section;
    }

    String systemName() {
        return systemField.getText();
    }

    Structure structure() {
        return (Structure) structureCombo.getSelectedItem();
    }

    List<StructureRig> rigs() {
        return fittedRigs.getOrDefault(structure(), List.of());
    }

    Structure refinery() {
        return refinery;
    }

    List<StructureRig> refineryRigs() {
        return fittedRigs.getOrDefault(refinery, List.of());
    }

    double tax() {
        return percent(taxSpinner);
    }

    Double typedBrokerFee() {
        return brokerFeeTyped ? percent(brokerSpinner) : null;
    }

    void save() {
        settings.set(SettingsDao.INDUSTRY_SYSTEM, systemName().strip());
        settings.set(SettingsDao.INDUSTRY_STRUCTURE, structure().name());
        settings.set(SettingsDao.INDUSTRY_FACILITY_TAX, String.valueOf(taxSpinner.getValue()));
        settings.set(SettingsDao.INDUSTRY_BROKER_FEE, String.valueOf(brokerSpinner.getValue()));
    }

    void show(IndustryService.Result calculated) {
        result = calculated;
        showRigs(calculated.productRigs());
        SolarSystem system = calculated.system();
        systemLabel.setText(system == null ? "System not found, cost index 0"
                : String.format(Locale.US, "%.1f  ·  cost index %.2f%%", system.roundedSecurity(),
                calculated.manufacturingIndex() * 100));
        SellingFees selling = calculated.selling();
        SellingFees inJita = calculated.hubFees().get(TradeHub.JITA);
        String seller = selling.characterName() == null ? "skills at level IV" : selling.characterName();
        salesTaxLabel.setText(String.format(Locale.US, "%.2f%%", selling.salesTax() * 100));
        sellerLabel.setText(seller);
        brokerResetButton.setToolTipText(String.format(Locale.US, "Use %s's broker fee in Jita 4-4 again: %.2f%%",
                seller, inJita.brokerFee() * 100));
        if (!brokerFeeTyped) {
            loading = true;
            try {
                brokerSpinner.setValue(Math.round(selling.brokerFee() * 100_000) / 1_000.0);
            } finally {
                loading = false;
            }
        }
    }

    private void restore() {
        systemField.setText(settings.getOrDefault(SettingsDao.INDUSTRY_SYSTEM, "Jita"));
        settings.getEnum(SettingsDao.INDUSTRY_STRUCTURE, Structure.class).ifPresent(structureCombo::setSelectedItem);
        for (Structure structure : Structure.values()) {
            if (structure.rigSize() != null) {
                fittedRigs.put(structure, StructureRigs.parse(
                        settings.getOrDefault(SettingsDao.INDUSTRY_RIGS + structure.name(), ""), structure));
            }
        }
        settings.getEnum(SettingsDao.INDUSTRY_REFINERY, Structure.class)
                .filter(Structure.REACTION_SITES::contains)
                .ifPresent(saved -> refinery = saved);
        taxSpinner.setValue(savedPercent(SettingsDao.INDUSTRY_FACILITY_TAX, 0));
        brokerFeeTyped = "true".equals(settings.getOrDefault(SettingsDao.INDUSTRY_BROKER_FEE_TYPED, ""));
        if (brokerFeeTyped) {
            brokerSpinner.setValue(savedPercent(SettingsDao.INDUSTRY_BROKER_FEE, 1.5));
        }
    }

    private void brokerFeeChanged() {
        if (loading) {
            return;
        }
        if (!brokerFeeTyped) {
            typeBrokerFee(true);
        }
        onChange.run();
    }

    private void typeBrokerFee(boolean typed) {
        brokerFeeTyped = typed;
        settings.set(SettingsDao.INDUSTRY_BROKER_FEE_TYPED, String.valueOf(typed));
        brokerResetButton.setVisible(typed);
    }

    private void updateStructureControls() {
        boolean structure = structureCombo.getSelectedItem() != Structure.NPC_STATION;
        rigsButton.setEnabled(structure);
        taxSpinner.setEnabled(structure);
        showRigs(null);
    }

    private void showRigs(List<StructureRig> forProduct) {
        Structure structure = structure();
        List<StructureRig> rigs = rigs();
        rigsButton.setText(structure.rigSize() == null ? "None in a station"
                : StructureRigsDialog.summary(rigs.size(), forProduct));
        String fitted = rigs.isEmpty() ? "No rigs are fitted"
                : "Fitted: " + rigs.stream().map(StructureRig::label).collect(Collectors.joining(", "));
        String used = forProduct == null || result == null || rigs.isEmpty() ? ""
                : forProduct.isEmpty() ? ". None of them counts for " + result.productName()
                : ". " + forProduct.size() + " count for " + result.productName() + ": " + forProduct.stream()
                .map(StructureRig::label).collect(Collectors.joining(", "));
        rigsButton.setToolTipText(structure.rigSize() == null ? "NPC stations have no rigs"
                : "The rigs of your " + structure + ", which count for the items they cover, the components you "
                + "build too. " + fitted + used + ". Click to change them");
        List<StructureRig> reactors = refineryRigs();
        refineryButton.setText(refinery + ", " + (reactors.isEmpty() ? "no rigs"
                : Text.count(reactors.size(), "rig")));
        refineryButton.setToolTipText("Where you run reactions when you build the chain from them, and its rigs. "
                + (reactors.isEmpty() ? "No rigs are fitted"
                : "Fitted: " + reactors.stream().map(StructureRig::label).collect(Collectors.joining(", ")))
                + ". Click to change them");
    }

    private IndustryCalculator.Security security() {
        SolarSystem system = result == null ? null : result.system();
        return system == null ? IndustryCalculator.Security.HIGH
                : IndustryCalculator.Security.of(system.roundedSecurity());
    }

    private void chooseRigs() {
        Structure structure = structure();
        StructureRigsDialog.choose(page(), structure + " Rigs", List.of(structure), structure, fittedRigs,
                        security(), "A rig counts only for the items it covers, the components you build in the "
                                + "chain too. Rigs count 1.9 times in low-sec and 2.1 times in null-sec and "
                                + "wormholes; Thukker rigs are made for low-sec. You can't fit two of a kind, "
                                + "such as the T1 and the T2.")
                .ifPresent(choice -> {
                    fittedRigs.put(choice.structure(), choice.rigs());
                    settings.set(SettingsDao.INDUSTRY_RIGS + choice.structure().name(),
                            StructureRigs.format(choice.rigs()));
                    showRigs(null);
                    onChange.run();
                });
    }

    private void chooseRefinery() {
        StructureRigsDialog.choose(page(), "Reactions", Structure.REACTION_SITES, refinery, fittedRigs, security(),
                        "Reactions run in low-sec and null-sec, in the system you build in. Reactor rigs count 1.1 "
                                + "times in null-sec and wormholes, and a Tatara takes 25% off the reaction time.")
                .ifPresent(choice -> {
                    refinery = choice.structure();
                    fittedRigs.put(choice.structure(), choice.rigs());
                    settings.set(SettingsDao.INDUSTRY_REFINERY, refinery.name());
                    settings.set(SettingsDao.INDUSTRY_RIGS + refinery.name(),
                            StructureRigs.format(choice.rigs()));
                    showRigs(null);
                    onChange.run();
                });
    }

    private Component page() {
        return SwingUtilities.getAncestorOfClass(TabPanel.class, section);
    }

    private static JSpinner percentSpinner(double value) {
        JSpinner spinner = Inputs.decimal(new SpinnerNumberModel(value, 0.0, 100.0, 0.1));
        ComboSizing.fix(spinner, 78);
        return spinner;
    }

    private static double percent(JSpinner spinner) {
        return ((Number) spinner.getValue()).doubleValue() / 100;
    }

    private static String systemDetail(SolarSystem system) {
        String security = String.format(Locale.US, "%.1f", system.roundedSecurity());
        return system.regionName() == null ? security : security + "  ·  " + system.regionName();
    }

    private double savedPercent(String key, double fallback) {
        return Math.clamp(settings.getDouble(key, fallback), 0, 100);
    }

    private JPanel layOut() {
        systemLabel.setToolTipText("The system's security status and manufacturing cost index");
        for (JButton button : List.of(rigsButton, refineryButton)) {
            button.setHorizontalAlignment(JButton.LEFT);
            ComboSizing.fix(button, RIG_BUTTON_WIDTH);
        }
        salesTaxLabel.setToolTipText("Your selling character's sales tax: 7.5% less 11% for each level of "
                + "Accounting");
        brokerSpinner.setToolTipText("Your selling character's broker fee in Jita 4-4: 3% less 0.3% for each level "
                + "of Broker Relations, and less with standings with the Caldari Navy and the Caldari State. Type "
                + "another for where you sell, such as a player structure");
        sellerLabel.setToolTipText("Your selling character, chosen in Characters. Its sales tax and broker fee "
                + "count here and in the Markets tab");
        sellerLabel.putClientProperty("html.disable", Boolean.TRUE);
        brokerResetButton.putClientProperty("JButton.buttonType", "toolBarButton");
        brokerResetButton.setMargin(new Insets(0, 2, 0, 2));
        brokerResetButton.setFocusable(false);

        CardForm form = new CardForm();
        int row = 0;
        form.field("System", systemField, row++, 1);
        GridBagConstraints underSystem = new GridBagConstraints();
        underSystem.gridx = 1;
        underSystem.gridy = row++;
        underSystem.anchor = GridBagConstraints.WEST;
        underSystem.insets = new Insets(0, 2, 4, 10);
        form.add(systemLabel, underSystem);
        form.field("Built in", structureCombo, row++, 1);
        form.field("Facility tax %", taxSpinner, row++, 1);
        form.field("Rigs", rigsButton, row++, 1);
        form.field("Reactions in", refineryButton, row++, 1);
        form.place(CardForm.heading("Selling", sellerLabel, brokerResetButton), 0, row++, 2);
        JPanel sellingRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        sellingRow.setOpaque(false);
        sellingRow.add(brokerSpinner);
        sellingRow.add(Box.createHorizontalStrut(14));
        sellingRow.add(UiColors.mutedLabel("Sales tax"));
        sellingRow.add(Box.createHorizontalStrut(8));
        sellingRow.add(salesTaxLabel);
        form.place(UiColors.mutedLabel("Broker fee %"), 0, row, 1);
        form.place(sellingRow, 1, row, 1);
        return form.section("Facility");
    }
}
