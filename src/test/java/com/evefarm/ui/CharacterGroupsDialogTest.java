package com.evefarm.ui;

import com.evefarm.model.Corporation;
import com.evefarm.model.EveCharacter;
import com.evefarm.service.ForecastSettings.Group;
import com.evefarm.ui.base.Answers;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.JCheckBox;
import javax.swing.JList;
import java.awt.GraphicsEnvironment;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class CharacterGroupsDialogTest {

    private static final long MALPAIS = 1L;
    private static final long SABINA = 2L;
    private static final long CORPORATION = 98L;
    private static final Group MINERS = new Group("Miners", List.of(SABINA), List.of(CORPORATION));
    private static final Group TRADERS = new Group("Traders", List.of(MALPAIS, SABINA), List.of());

    private List<Group> saved;
    private Map<String, String> renamed;
    private CharacterGroupsDialog dialog;

    private static EveCharacter character(long id, String name) {
        return new EveCharacter(id, name, List.of(), Instant.EPOCH);
    }

    private void open(Group... groups) {
        assumeFalse(GraphicsEnvironment.isHeadless());
        dialog = inTheWindow(() -> new CharacterGroupsDialog(null,
                List.of(character(MALPAIS, "Malpais Legate"), character(SABINA, "Sabina")),
                List.of(new Corporation(CORPORATION, "Isolated", "ISO")), List.of(groups), (result, renames) -> {
                    saved = result;
                    renamed = renames;
                }));
    }

    @AfterEach
    void tearDown() {
        if (dialog != null) {
            runInTheWindow(dialog::dispose);
        }
    }

    private JList<?> list() {
        return Parts.all(dialog, JList.class).getFirst();
    }

    private List<String> names() {
        return IntStream.range(0, list().getModel().getSize())
                .mapToObj(i -> String.valueOf(list().getModel().getElementAt(i))).toList();
    }

    private List<String> members() {
        return Parts.all(dialog, JCheckBox.class).stream().filter(JCheckBox::isSelected).map(JCheckBox::getText)
                .toList();
    }

    @Test
    void theMembersOfAGroupAreShownAndChanged() {
        open(MINERS, TRADERS);
        assertEquals(List.of("Miners", "Traders"), names());
        assertEquals(List.of("Sabina", "Isolated [ISO]"), members());

        Parts.press(dialog, "Malpais Legate");
        Parts.press(dialog, "Sabina");
        runInTheWindow(() -> list().setSelectedIndex(1));
        assertEquals(List.of("Malpais Legate", "Sabina"), members());
        Parts.press(dialog, "Save");

        assertEquals(List.of(new Group("Miners", List.of(MALPAIS), List.of(CORPORATION)), TRADERS), saved);
        assertEquals(Map.of(), renamed);
        assertFalse(dialog.isDisplayable());
    }

    @Test
    void groupsAreMadeRenamedAndDeleted() {
        open(MINERS, TRADERS);
        try (Answers answers = new Answers().then(" Haulers ", "Traders", "Rock crushers", null)) {
            Parts.press(dialog, "New...");
            assertEquals("Haulers", list().getSelectedValue());
            assertEquals(List.of(), members());
            Parts.press(dialog, "Malpais Legate");

            Parts.press(dialog, "Rename...");
            assertEquals("There is already a group called Traders.", answers.said().getLast());

            runInTheWindow(() -> list().setSelectedIndex(0));
            Parts.press(dialog, "Rename...");
            assertEquals(List.of("Rock crushers", "Traders", "Haulers"), names());
            assertEquals(List.of("Sabina", "Isolated [ISO]"), members());
            Parts.press(dialog, "Rename...");

            runInTheWindow(() -> list().setSelectedIndex(1));
            Parts.press(dialog, "Delete");
            assertEquals("Rock crushers", list().getSelectedValue());
        }
        Parts.press(dialog, "Save");

        assertEquals(List.of(new Group("Rock crushers", List.of(SABINA), List.of(CORPORATION)),
                new Group("Haulers", List.of(MALPAIS), List.of())), saved);
        assertEquals(Map.of("Miners", "Rock crushers"), renamed);
    }

    @Test
    void withoutAGroupThereIsNothingToTick() {
        open();

        assertTrue(Parts.all(dialog, JCheckBox.class).stream().noneMatch(JCheckBox::isEnabled));
        assertFalse(Parts.button(dialog, "Rename...").isEnabled());
        assertFalse(Parts.button(dialog, "Delete").isEnabled());
        assertTrue(Parts.button(dialog, "New...").isEnabled());
        Parts.press(dialog, "Cancel");
        assertNull(saved, "nothing is saved");
    }
}
