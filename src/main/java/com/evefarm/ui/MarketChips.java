package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.service.MarketPlaces;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.ComboFilter;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Tile;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

final class MarketChips extends JPanel {

    static final int MOST = 8;
    private static final int FEWEST = 2;
    private static final String ADD = "Add a market...";

    private final transient SettingsDao settings;
    private final transient Runnable onChanged;
    private final JComboBox<Object> addCombo = new JComboBox<>();
    private final transient List<MarketPlace> markets;
    private transient MarketPlace against;
    private boolean filling;

    MarketChips(SettingsDao settings, Runnable onChanged) {
        super(new WrapFlowLayout(6, 2));
        this.settings = settings;
        this.onChanged = onChanged;
        markets = new ArrayList<>(saved(settings.getOrDefault(SettingsDao.COMPARE_MARKETS, "")));
        against = MarketPlaces.byId(settings.getOrDefault(SettingsDao.COMPARE_AGAINST, ""))
                .filter(markets::contains).orElse(markets.getFirst());
        ComboFilter.install(addCombo);
        addCombo.addActionListener(e -> {
            if (!filling && addCombo.getSelectedItem() instanceof MarketPlace place) {
                markets.add(place);
                changed();
            }
        });
        showChips();
    }

    static List<MarketPlace> saved(String ids) {
        List<MarketPlace> saved = Arrays.stream(ids.split(",")).map(MarketPlaces::byId).flatMap(Optional::stream)
                .distinct().limit(MOST).toList();
        return saved.size() < FEWEST ? MarketPlaces.hubs() : saved;
    }

    List<MarketPlace> markets() {
        return List.copyOf(markets);
    }

    MarketPlace against() {
        return against;
    }

    private void changed() {
        if (!markets.contains(against)) {
            against = markets.getFirst();
        }
        settings.set(SettingsDao.COMPARE_MARKETS,
                markets.stream().map(market -> String.valueOf(market.id())).collect(Collectors.joining(",")));
        settings.set(SettingsDao.COMPARE_AGAINST, String.valueOf(against.id()));
        showChips();
        onChanged.run();
    }

    private void showChips() {
        filling = true;
        try {
            removeAll();
            add(UiColors.mutedLabel("Markets"));
            markets.forEach(market -> add(chip(market)));
            addCombo.removeAllItems();
            addCombo.addItem(ADD);
            MarketPlaces.all().stream().filter(place -> !markets.contains(place)).forEach(addCombo::addItem);
            addCombo.setEnabled(markets.size() < MOST);
            addCombo.setToolTipText(markets.size() < MOST ? "Compare one more trade hub or region"
                    : "At most " + MOST + " markets fit side by side");
            ComboSizing.fix(addCombo, ComboSizing.NAME_WIDTH);
            add(addCombo);
        } finally {
            filling = false;
        }
        revalidate();
        repaint();
    }

    private Tile chip(MarketPlace market) {
        boolean chosen = market.equals(against);
        Tile chip = new Tile(Layouts.border(4, 0));
        JLabel name = new JLabel(market.toString());
        chip.setBorder(Borders.empty(3, 10, 3, markets.size() > FEWEST ? 3 : 10));
        chip.add(name, BorderLayout.CENTER);
        if (markets.size() > FEWEST) {
            JButton remove = new JButton(Icons.CLOSE);
            remove.putClientProperty("JButton.buttonType", "toolBarButton");
            remove.setToolTipText("Stop comparing " + market.name());
            remove.setFocusable(false);
            remove.addActionListener(e -> {
                markets.remove(market);
                changed();
            });
            chip.add(remove, BorderLayout.EAST);
        }
        if (chosen) {
            chip.fill(Tile.chosen(this));
            chip.setToolTipText("The others are compared to " + market.name());
        } else {
            chip.fill(Tile.opened(this), Tile.pointedInOpened(this), chip);
            chip.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            chip.setToolTipText("Click to compare the others to " + market.name());
            Clicks.each(chip, point -> chip.contains(point) ? market : null, clicked -> {
                against = clicked;
                changed();
            });
        }
        return chip;
    }
}
