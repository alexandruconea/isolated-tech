package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.Refinery;
import com.evefarm.model.Refinery.Implant;
import com.evefarm.model.RefiningSetup;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class RefiningSetupDialogTest {

    private static final long RAND = 42;

    private final AppContext context = SavedMarket.open(database -> {
        new CharacterDao(database).upsert(RAND, "Rand", List.of(), "a");
        new CharacterSkillDao(database).save(new CharacterSkills(RAND, List.of(),
                new CharacterAttributes(20, 20, 20, 20, 20), List.of(27169), 0, 0, null, null, null,
                Instant.EPOCH.toString()));
    });
    private int saved;

    @BeforeEach
    void setUp() {
        assumeFalse(GraphicsEnvironment.isHeadless());
    }

    private void withDialog(Consumer<RefiningSetupDialog> check) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RefiningSetupDialog dialog = new RefiningSetupDialog(null, context.characterService,
                    context.refiningService, () -> saved++);
            try {
                check.accept(dialog);
            } finally {
                dialog.dispose();
            }
        });
    }

    private static <T> JComboBox<?> combo(RefiningSetupDialog dialog, Class<T> of) {
        return Parts.all(dialog, JComboBox.class).stream().filter(combo -> of.isInstance(combo.getItemAt(0)))
                .findFirst().orElseThrow();
    }

    @Test
    void onlyThePartsOfTheChosenWayCanBeChanged() throws Exception {
        withDialog(dialog -> {
            JSpinner yield = Parts.all(dialog, JSpinner.class).getFirst();
            assertTrue(yield.isEnabled());
            assertFalse(combo(dialog, Refinery.class).isEnabled());

            Parts.button(dialog, "Worked out from skills and structure").doClick();
            assertFalse(yield.isEnabled());
            assertTrue(combo(dialog, Refinery.class).isEnabled());
            assertTrue(combo(dialog, Refinery.Rig.class).isEnabled());

            combo(dialog, Refinery.class).setSelectedItem(Refinery.STATION);
            assertFalse(combo(dialog, Refinery.Rig.class).isEnabled(), "a station has no rigs");
        });
    }

    @Test
    void theYieldsFollowWhatIsChosen() throws Exception {
        withDialog(dialog -> {
            assertTrue(Parts.texts(dialog).contains("90.6%"), () -> Parts.texts(dialog).toString());
            Parts.all(dialog, JSpinner.class).getFirst().setValue(72.5);
            assertTrue(Parts.texts(dialog).contains("72.5%"));
            assertFalse(Parts.texts(dialog).contains("90.6%"));
        });
    }

    @Test
    void choosingACharacterFillsInTheirImplantAndSavingKeepsIt() throws Exception {
        withDialog(dialog -> {
            Parts.button(dialog, "Worked out from skills and structure").doClick();
            CharacterCombo characters = Parts.all(dialog, CharacterCombo.class).getFirst();
            characters.setSelectedIndex(characters.getItemCount() - 1);
            assertEquals(Implant.RX_802, combo(dialog, Implant.class).getSelectedItem());
            Parts.button(dialog, "Save").doClick();
        });

        assertEquals(1, saved);
        RefiningSetup setup = context.refiningService.setup();
        assertTrue(setup.workedOut());
        assertEquals(RAND, setup.characterId());
        assertEquals(Implant.RX_802, setup.implant());
    }
}
