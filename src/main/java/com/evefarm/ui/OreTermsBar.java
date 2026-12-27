package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.service.CharacterService;
import com.evefarm.service.Refining;
import com.evefarm.service.RefiningService;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;

final class OreTermsBar extends JPanel {

    private static final PriceTerms.Keys KEYS =
            new PriceTerms.Keys(SettingsDao.ORE_MARKET, SettingsDao.ORE_PRICE, SettingsDao.ORE_AFTER_FEES);

    private final transient PriceTerms priceTerms;
    private final RefiningSetupButton refiningButton;
    private final JComponent refiningPart;
    private final JPanel first = new JPanel(new WrapFlowLayout(0, 4));
    private final JPanel second = new JPanel(new WrapFlowLayout(0, 4));
    private final JLabel status = new ClippedLabel();

    OreTermsBar(SettingsDao settingsDao, CharacterService characterService, RefiningService refiningService,
                PriceTerms.Loading loading, Runnable onChanged, Runnable onRefining) {
        super(new BorderLayout());
        priceTerms = new PriceTerms(settingsDao, KEYS, loading, onChanged);
        refiningButton = new RefiningSetupButton(characterService, refiningService, onRefining);
        refiningPart = part("Refining", refiningButton);
        first.add(part("Market", priceTerms.market()));
        first.add(part("Price", priceTerms.price()));
        first.add(refiningPart);
        JPanel controls = new JPanel(new BorderLayout());
        controls.add(first, BorderLayout.NORTH);
        controls.add(second, BorderLayout.SOUTH);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        actions.add(priceTerms.refresh());
        JPanel top = new JPanel(new BorderLayout());
        top.add(controls, BorderLayout.CENTER);
        top.add(actions, BorderLayout.EAST);
        status.setForeground(UiColors.muted());
        status.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 0));
        setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 12));
        add(top, BorderLayout.NORTH);
        add(status, BorderLayout.SOUTH);
    }

    static JComponent part(String name, Component input) {
        return WrapFlowLayout.group(UiColors.mutedLabel(name), input, Box.createHorizontalStrut(4));
    }

    void addPart(JComponent part) {
        first.add(part);
    }

    void addFeesHere() {
        first.add(WrapFlowLayout.group(priceTerms.fees()));
    }

    void addPartBelow(JComponent part) {
        second.add(part);
    }

    void showRefining(boolean shown) {
        refiningPart.setVisible(shown);
    }

    void show(Refining refining) {
        refiningButton.show(refining);
    }

    void say(String text) {
        status.setText(text);
    }

    MarketPlace place() {
        return priceTerms.place();
    }

    PriceTerms.Terms terms() {
        return priceTerms.terms();
    }

    void reload() {
        priceTerms.reload();
    }
}
