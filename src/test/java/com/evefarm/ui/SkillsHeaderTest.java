package com.evefarm.ui;

import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.EveCharacter;
import com.evefarm.service.CharacterService;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Rectangle;
import java.time.Instant;
import java.util.List;

import static com.evefarm.ui.base.Parts.layOut;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class SkillsHeaderTest {

    private static final EveCharacter PILOT = new EveCharacter(2_124_165_849L, "Aurelia Vex", List.of(),
            Instant.EPOCH);
    private static final CharacterSkills SKILLS = new CharacterSkills(PILOT.characterId(), List.of(),
            new CharacterAttributes(17, 20, 21, 27, 24), List.of(), 6_000_000, 0, 1, null, null,
            "2026-12-01T10:00:00Z");

    @Test
    void aMessageThatDoesNotFitNextToTheSkillPointsIsSeenUnderThem() throws Exception {
        JLabel message = new JLabel("8 trained skill level(s) were taken off the plan.");

        JPanel rows = inTheWindow(() -> {
            SkillsHeader header = new SkillsHeader(new JPanel(), (accelerator, end) -> {
            });
            JPanel made = header.rows(new CharacterCombo(mock(CharacterService.class), List.of()), message);
            header.show(PILOT, SKILLS, null);
            for (int pass = 0; pass < 3; pass++) {
                made.setSize(420, made.getPreferredSize().height);
                layOut(made);
            }
            return made;
        });

        Rectangle seen = SwingUtilities.convertRectangle(message.getParent(), message.getBounds(), rows);
        assertTrue(message.getY() > 0, "it doesn't fit on the first line");
        assertTrue(new Rectangle(rows.getSize()).contains(seen), () -> seen + " in " + rows.getSize());
    }
}
