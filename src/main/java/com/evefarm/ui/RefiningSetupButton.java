package com.evefarm.ui;

import com.evefarm.model.OreKind;
import com.evefarm.model.RefiningSetup;
import com.evefarm.service.CharacterService;
import com.evefarm.service.Refining;
import com.evefarm.service.RefiningService;
import com.evefarm.ui.base.Icons;

import javax.swing.JButton;
import javax.swing.SwingUtilities;

final class RefiningSetupButton extends JButton {

    private final transient CharacterService characterService;

    RefiningSetupButton(CharacterService characterService, RefiningService refiningService, Runnable onChanged) {
        super(" ", Icons.EDIT);
        this.characterService = characterService;
        setToolTipText("Set your refining yield: one for everything, or worked out from a character's skills, the "
                + "structure, its rigs and the implant");
        addActionListener(e -> new RefiningSetupDialog(SwingUtilities.getWindowAncestor(this), characterService,
                refiningService, () -> {
            show(refiningService.refining());
            onChanged.run();
        }).setVisible(true));
        show(new Refining(refiningService.setup(), skill -> 5));
    }

    void show(Refining refining) {
        setText(describe(refining, nameOf(refining.setup().characterId())));
    }

    private String nameOf(Long characterId) {
        return characterId == null ? null : characterService.listCharacters().stream()
                .filter(character -> character.characterId() == characterId)
                .map(character -> character.characterName()).findFirst().orElse(null);
    }

    static String describe(Refining refining, String characterName) {
        RefiningSetup setup = refining.setup();
        String yield = OreValuesTableModel.percent(refining.yieldOf(OreKind.ORE, Refining.SIMPLE_ORES));
        if (!setup.workedOut()) {
            return yield + " for everything";
        }
        return "Up to " + yield + ", " + (characterName == null ? "all skills at V" : characterName) + " in "
                + setup.refinery();
    }
}
