package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.SellingFees;
import com.evefarm.service.MarketPlaces;
import com.evefarm.service.OreValues;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Icons;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;

final class PriceTerms {

    private final SettingsDao settings;
    private final Keys keys;
    private final Runnable onChanged;
    private final MarketCombo marketCombo;
    private final JComboBox<MarketPrice> priceCombo = new JComboBox<>(MarketPrice.values());
    private final JCheckBox feesBox = new JCheckBox("After tax and fees");
    private final JButton refreshButton = new JButton("Refresh Prices", Icons.REFRESH);
    private boolean filling;

    interface Loading {

        void load(boolean again);
    }

    record Keys(String market, String price, String afterFees) {
    }

    record Terms(MarketPrice price, boolean afterFees) {

        double fees(SellingFees fees) {
            return afterFees ? OreValues.fees(fees, price) : 0;
        }
    }

    PriceTerms(SettingsDao settings, Keys keys, Loading loading, Runnable onChanged) {
        this.settings = settings;
        this.keys = keys;
        this.onChanged = onChanged;
        marketCombo = new MarketCombo(settings, keys.market(), MarketPlaces.all(), MarketPlace.JITA,
                () -> loading.load(false));
        priceCombo.setToolTipText("Traded Average is what was really paid in the region over the last 7 days. The "
                + "others come from the orders listed now, which nobody may be paying");
        ComboSizing.options(priceCombo);
        feesBox.setToolTipText("Take off the sales tax and the broker fee of your selling character. Selling to buy "
                + "orders costs no broker fee");
        refreshButton.setToolTipText("Read today's prices again. They are read by themselves every 30 minutes");
        refreshButton.addActionListener(e -> loading.load(true));
        reload();
        priceCombo.addActionListener(e -> changed());
        feesBox.addActionListener(e -> changed());
    }

    static MarketPlace savedPlace(SettingsDao settings, Keys keys) {
        return MarketPlaces.byId(settings.getOrDefault(keys.market(), "")).orElse(MarketPlace.JITA);
    }

    static Terms savedTerms(SettingsDao settings, Keys keys) {
        return new Terms(settings.getEnum(keys.price(), MarketPrice.class).orElse(MarketPrice.TRADED),
                !"false".equals(settings.getOrDefault(keys.afterFees(), "")));
    }

    JComponent market() {
        return marketCombo;
    }

    JComponent price() {
        return priceCombo;
    }

    JComponent fees() {
        return feesBox;
    }

    JButton refresh() {
        return refreshButton;
    }

    MarketPlace place() {
        return marketCombo.place();
    }

    Terms terms() {
        return new Terms((MarketPrice) priceCombo.getSelectedItem(), feesBox.isSelected());
    }

    void reload() {
        filling = true;
        try {
            Terms saved = savedTerms(settings, keys);
            marketCombo.reload();
            priceCombo.setSelectedItem(saved.price());
            feesBox.setSelected(saved.afterFees());
        } finally {
            filling = false;
        }
    }

    private void changed() {
        if (!filling) {
            Terms terms = terms();
            settings.set(keys.price(), terms.price().name());
            settings.set(keys.afterFees(), String.valueOf(terms.afterFees()));
            onChanged.run();
        }
    }
}
