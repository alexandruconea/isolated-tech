package com.evefarm.ui;

import com.evefarm.model.SkillInfo;
import com.evefarm.model.SkillRequirement;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class SkillBrowserDialogTest {

    private static final int DRONES = 3436;
    private static final int INTERFACING = 3442;
    private static final int FIGHTERS = 23069;
    private static final int UNKNOWN = 9999;
    private static final List<String> LEVELS = List.of("I", "II", "III", "IV", "V");

    private final Map<Integer, SkillInfo> catalog = new HashMap<>();
    private final Map<Integer, Integer> planned = new HashMap<>(Map.of(INTERFACING, 4));
    private SkillBrowserDialog dialog;

    private void skill(int id, String name, String description, SkillRequirement... requirements) {
        catalog.put(id, new SkillInfo(id, name, "Drones", description, 5, "Memory", "Perception",
                List.of(requirements)));
    }

    @BeforeEach
    void setUp() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        skill(DRONES, "Drones", "One more drone per level.");
        skill(INTERFACING, "Drone Interfacing", "More drone damage.", new SkillRequirement(DRONES, 5));
        skill(FIGHTERS, "Fighters", "Fighter damage.", new SkillRequirement(DRONES, 5),
                new SkillRequirement(INTERFACING, 4), new SkillRequirement(UNKNOWN, 1));
        dialog = inTheWindow(() -> new SkillBrowserDialog(null, "Carrier", catalog, Map.of(DRONES, 5, INTERFACING, 2),
                new SkillBrowserDialog.PlanAccess() {
                    @Override
                    public int plannedLevel(int skillId) {
                        return planned.getOrDefault(skillId, 0);
                    }

                    @Override
                    public void add(int skillId, int level) {
                        planned.put(skillId, level);
                    }
                }));
    }

    @AfterEach
    void close() {
        if (dialog != null) {
            runInTheWindow(dialog::dispose);
        }
    }

    private void choose(String name) {
        runInTheWindow(() -> {
            Parts.all(dialog, JTextField.class).getFirst().setText(name);
            SkillList list = Parts.all(dialog, SkillList.class).getFirst();
            list.setSelectedIndex(IntStream.range(0, list.getModel().getSize())
                    .filter(row -> name.equals(list.getModel().getElementAt(row).toString())).max().orElseThrow());
        });
    }

    private String area(int index) {
        return Parts.all(dialog, JTextArea.class).get(index).getText();
    }

    private List<String> canBePlannedTo() {
        return LEVELS.stream().filter(level -> Parts.button(dialog, "Plan to " + level).isEnabled()).toList();
    }

    private void assertShown(String... texts) {
        assertTrue(Parts.texts(dialog).containsAll(List.of(texts)), () -> Parts.texts(dialog).toString());
    }

    @Test
    void aSkillIsShownWithWhatItNeedsAndWhatIsMissing() {
        assertShown("Choose a skill");
        assertEquals(List.of(), canBePlannedTo());

        choose("Fighters");

        assertShown("Fighters", "Drones  ·  Rank 5  ·  Memory / Perception", "Not trained");
        assertEquals("""
                Drones V  ·  trained
                Drone Interfacing IV  ·  planned
                Skill #9999 I  ·  missing""", area(0));
        assertEquals("Fighter damage.", area(1));
        assertEquals(LEVELS, canBePlannedTo());
    }

    @Test
    void onlyHigherLevelsThanTheTrainedAndPlannedOnesCanBeAdded() {
        choose("Drone Interfacing");
        assertShown("Trained to level II  ·  planned to IV");
        assertEquals(List.of("V"), canBePlannedTo());

        Parts.press(dialog, "Plan to V");

        assertEquals(5, planned.get(INTERFACING));
        assertShown("Trained to level II  ·  planned to V");
        assertEquals(List.of(), canBePlannedTo());
    }

    @Test
    void itsTextsFollowTheDivider() {
        choose("Fighters");
        runInTheWindow(dialog::addNotify);
        JSplitPane split = Parts.all(dialog, JSplitPane.class).getFirst();
        for (int place : new int[] {200, 500, 320}) {
            runInTheWindow(() -> {
                split.setDividerLocation(place);
                dialog.validate();
            });
            assertTheDescriptionFillsItsPlace("divided at " + place);
        }
    }

    private void assertTheDescriptionFillsItsPlace(String when) {
        JTextArea description = Parts.all(dialog, JTextArea.class).getLast();
        JViewport shown = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, description);
        assertTrue(shown.getWidth() > 200, when);
        assertEquals(shown.getWidth(), description.getWidth(), when);
    }

    @Test
    @ExtendWith(ScaledLook.class)
    void itsTextsAreAsWideAsTheirPlaceAfterTheScaleChanged() {
        choose("Fighters");
        runInTheWindow(dialog::addNotify);
        for (int percent : new int[] {150, 100}) {
            ScaledLook.scale(percent);
            runInTheWindow(() -> assertTheDescriptionFillsItsPlace(percent + "%"));
        }
    }

    @Test
    void aSkillThatNeedsNothingSaysSo() {
        choose("Drones");

        assertEquals("Nothing - you can train it straight away.", area(0));
        assertShown("Trained to level V");
        assertEquals(List.of(), canBePlannedTo());
        assertEquals("Add Skills - Carrier", dialog.getTitle());
        assertEquals("One more drone per level.", area(1));
    }
}
