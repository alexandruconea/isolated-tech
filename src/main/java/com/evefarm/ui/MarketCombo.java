package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.service.MarketPlaces;
import com.evefarm.ui.base.ComboFilter;
import com.evefarm.ui.base.ComboSizing;

import javax.swing.JComboBox;
import java.util.List;

final class MarketCombo extends JComboBox<MarketPlace> {

    private static final int WIDTH = 190;

    private final transient SettingsDao settingsDao;
    private final String key;
    private final transient MarketPlace usual;
    private transient MarketPlace chosen;

    MarketCombo(SettingsDao settingsDao, String key, List<MarketPlace> places, MarketPlace usual, Runnable onChosen) {
        super(places.toArray(new MarketPlace[0]));
        this.settingsDao = settingsDao;
        this.key = key;
        this.usual = usual;
        ComboSizing.fix(this, WIDTH);
        ComboFilter.install(this);
        reload();
        addActionListener(e -> {
            if (!place().equals(chosen)) {
                chosen = place();
                settingsDao.set(key, String.valueOf(chosen.id()));
                onChosen.run();
            }
        });
    }

    void reload() {
        chosen = MarketPlaces.byId(settingsDao.getOrDefault(key, "")).orElse(usual);
        setSelectedItem(chosen);
    }

    MarketPlace place() {
        return getSelectedItem() instanceof MarketPlace place ? place : usual;
    }
}
