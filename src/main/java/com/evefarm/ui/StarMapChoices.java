package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.WrapFlowLayout;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import java.util.List;

final class StarMapChoices {

    interface Page {

        void layerChosen();

        void charactersChosen();

        void wormholesChosen();
    }

    private final SettingsDao settingsDao;
    private final JComboBox<StarMapLayer> layerCombo = new JComboBox<>(StarMapLayer.values());
    private final JCheckBox charactersCheck = new JCheckBox("My characters");
    private final JCheckBox wormholesCheck = new JCheckBox("Thera and Turnur");

    StarMapChoices(SettingsDao settingsDao, Page page) {
        this.settingsDao = settingsDao;
        settingsDao.getEnum(SettingsDao.STAR_MAP_LAYER, StarMapLayer.class).ifPresent(layerCombo::setSelectedItem);
        layerCombo.setMaximumRowCount(StarMapLayer.values().length);
        layerCombo.setToolTipText(layer().description());
        layerCombo.addActionListener(e -> {
            settingsDao.set(SettingsDao.STAR_MAP_LAYER, layer().name());
            layerCombo.setToolTipText(layer().description());
            page.layerChosen();
        });
        charactersCheck.setToolTipText("Show where your characters are. Isolated Tech asks EVE once a minute, only "
                + "while the map or its overlay is open.");
        wormholesCheck.setToolTipText("Show the wormholes of Thera and Turnur on the map. While the map or "
                + "its overlay is open, they are read from eve-scout.com every 5 minutes.");
        remember(charactersCheck, SettingsDao.STAR_MAP_CHARACTERS, page::charactersChosen);
        remember(wormholesCheck, SettingsDao.STAR_MAP_WORMHOLES, page::wormholesChosen);
    }

    private void remember(JCheckBox check, String key, Runnable chosen) {
        check.setSelected("true".equals(settingsDao.getOrDefault(key, "false")));
        check.addItemListener(e -> {
            settingsDao.set(key, String.valueOf(check.isSelected()));
            chosen.run();
        });
    }

    List<JComponent> parts() {
        return List.of(WrapFlowLayout.group(new JLabel("Show:"), layerCombo), charactersCheck, wormholesCheck);
    }

    StarMapLayer layer() {
        return (StarMapLayer) layerCombo.getSelectedItem();
    }

    boolean showsCharacters() {
        return charactersCheck.isSelected();
    }

    boolean showsWormholes() {
        return wormholesCheck.isSelected();
    }

    void backToNormal() {
        layerCombo.setSelectedItem(StarMapLayer.SECURITY);
        charactersCheck.setSelected(false);
        wormholesCheck.setSelected(false);
    }
}
