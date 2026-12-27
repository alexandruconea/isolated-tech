package com.evefarm.ui;

import com.evefarm.ui.DataUpdater.Category;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import java.awt.GraphicsEnvironment;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UpdateDialogTest {

    private static final Category ASSETS = category("assets", "Assets");
    private static final Category JOURNAL = category("journal", "Journal");
    private static final Category SKILLS = category("skills", "Skills");
    private static final Category TRACKER = category("tracker", "Tracker Snapshot");

    private final DataUpdater updater = mock(DataUpdater.class);
    private UpdateDialog dialog;

    private static JCheckBox box(boolean ticked, boolean enabled) {
        JCheckBox box = new JCheckBox("Assets", ticked);
        box.setEnabled(enabled);
        return box;
    }

    @Test
    void allIsTickedWhenEveryLineThatCanUpdateIsTicked() {
        assertTrue(UpdateDialog.allTicked(List.of(box(true, true), box(true, true))));
        assertTrue(UpdateDialog.allTicked(List.of(box(true, true), box(false, false))),
                "a line that is still waiting doesn't count");
    }

    @Test
    void allIsClearWhenALineIsClearOrNothingCanUpdate() {
        assertFalse(UpdateDialog.allTicked(List.of(box(true, true), box(false, true))));
        assertFalse(UpdateDialog.allTicked(List.of(box(true, false), box(true, false))));
        assertFalse(UpdateDialog.allTicked(List.of()));
    }

    private static Category category(String key, String label) {
        return new Category(key, label, Duration.ofHours(1), true, (characters, failures) -> {
        });
    }

    private void open() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        when(updater.categories()).thenReturn(List.of(ASSETS, JOURNAL, SKILLS, TRACKER));
        when(updater.readyAt(any())).thenReturn(Instant.EPOCH);
        when(updater.readyAt(JOURNAL)).thenReturn(Instant.now().plus(Duration.ofMinutes(90)));
        when(updater.isPending(SKILLS)).thenReturn(true);
        dialog = inTheWindow(() -> new UpdateDialog(null, updater));
    }

    @AfterEach
    void tearDown() {
        if (dialog != null) {
            runInTheWindow(dialog::dispose);
        }
    }

    private List<JCheckBox> boxes() {
        return Parts.all(dialog, JCheckBox.class);
    }

    private List<Boolean> ticked() {
        return boxes().stream().map(JCheckBox::isSelected).toList();
    }

    private void click(int box) {
        runInTheWindow(() -> boxes().get(box).doClick());
    }

    @Test
    void whatCanBeUpdatedNowIsUpdatedAndTheWindowCloses() {
        open();
        assertEquals(List.of("Now", "1h 29m", "Updating", "Now", "Update", "Close"),
                Parts.all(dialog, JButton.class).stream().map(JButton::getText).filter(text -> !text.isEmpty())
                        .toList());
        assertEquals(List.of(true, true, false, false, true), boxes().stream().map(JCheckBox::isEnabled).toList());

        Parts.press(dialog, "Update");

        verify(updater).update(List.of("assets", "tracker"), false);
        verify(updater).removeListener(any());
        assertFalse(dialog.isDisplayable());
    }

    @Test
    void allFollowsTheLinesThatCanBeUpdated() {
        open();
        click(0);
        assertEquals(List.of(false, false, true, true, false), ticked(), "the lines that wait stay as they are");

        click(1);
        assertEquals(List.of(false, true, true, true, false), ticked());
        click(4);
        assertEquals(List.of(true, true, true, true, true), ticked());
    }

    @Test
    void oneLineIsUpdatedForTheFirstCharacterWhileTheWindowStaysOpen() {
        open();
        Parts.press(dialog, "First Character");

        Parts.press(dialog, "Now");

        verify(updater).update(List.of("assets"), true);
        assertTrue(dialog.isDisplayable());
    }
}
