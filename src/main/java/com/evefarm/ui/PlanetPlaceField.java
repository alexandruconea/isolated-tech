package com.evefarm.ui;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.StarMap;
import com.evefarm.service.PlanetPlaces;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.InlineCompletion;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.List;

final class PlanetPlaceField {

    static final int MOST_JUMPS = 10;
    private static final int SUGGESTIONS = 12;
    private static final int WIDTH = 200;

    private final PlanetPlaces places;
    private final Chosen onChosen;
    private final JTextField field = new JTextField();
    private final JSpinner jumpsSpinner = Inputs.whole(new SpinnerNumberModel(0, 0, MOST_JUMPS, 1));
    private final JLabel jumpsLabel = UiColors.mutedLabel("jumps");
    private final JComponent where;
    private final JComponent around;
    private StarMap.Place place;
    private boolean filling;

    interface Chosen {

        void choose(StarMap.Place place, int jumpsAround);
    }

    PlanetPlaceField(PlanetPlaces places, Chosen onChosen, Runnable browse) {
        this.places = places;
        this.onChosen = onChosen;
        Inputs.search(field, "Constellation or system");
        field.setToolTipText("Where your colonies are going to be: a constellation, a system or a wormhole such as "
                + "J105443");
        ComboSizing.fix(field, WIDTH);
        SuggestionPopup.install(field, InlineCompletion.Use.KNOWN_NAME, text -> places.suggest(text, SUGGESTIONS),
                StarMap.Place::name, StarMap.Place::detail);
        field.addActionListener(e -> typed(true));
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                typed(false);
            }
        });
        JButton browseButton = new JButton("Browse...");
        browseButton.setToolTipText("Compare every constellation: its planets, what it has for your product and how "
                + "much you could make there");
        browseButton.addActionListener(e -> browse.run());
        jumpsSpinner.setToolTipText("Also use the planets of the systems around it, up to this many jumps away");
        jumpsSpinner.addChangeListener(e -> {
            jumpsLabel.setText(jumps() == 1 ? "jump" : "jumps");
            if (!filling && place != null) {
                onChosen.choose(place, jumps());
            }
        });
        where = WrapFlowLayout.group(UiColors.mutedLabel("Where"), field, browseButton);
        around = WrapFlowLayout.group(UiColors.mutedLabel("within"), jumpsSpinner, jumpsLabel);
    }

    List<JComponent> parts() {
        return List.of(where, around);
    }

    void show(StarMap.Place shown, int jumpsAround) {
        place = shown;
        filling = true;
        try {
            field.setText(shown == null ? "" : shown.name());
            jumpsSpinner.setValue(Math.clamp(jumpsAround, 0, MOST_JUMPS));
            around.setVisible(shown != null && shown.kind() == StarMap.Kind.SYSTEM && places.system(shown.id())
                    .filter(system -> system.space() != Space.WORMHOLE).isPresent());
        } finally {
            filling = false;
        }
    }

    private int jumps() {
        return ((Number) jumpsSpinner.getValue()).intValue();
    }

    private void typed(boolean asked) {
        String text = field.getText().strip();
        if (place != null && place.name().equalsIgnoreCase(text)) {
            return;
        }
        StarMap.Place found = places.suggest(text, 1).stream()
                .filter(candidate -> asked || candidate.name().equalsIgnoreCase(text)).findFirst().orElse(null);
        if (found != null) {
            onChosen.choose(found, 0);
        } else if (!asked) {
            field.setText(place == null ? "" : place.name());
        } else if (!text.isEmpty()) {
            Inputs.reject(field, "No constellation or system with planets is called that.");
        }
    }
}
