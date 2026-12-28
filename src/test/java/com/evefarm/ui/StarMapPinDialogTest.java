package com.evefarm.ui;

import com.evefarm.ui.StarMapPins.Pin;
import com.evefarm.ui.StarMapPins.Tone;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import javax.swing.AbstractButton;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;

import static com.evefarm.model.StarMapFixture.JITA;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

class StarMapPinDialogTest {

    private final List<Pin> saved = new ArrayList<>();
    private int removed;
    private StarMapPinDialog dialog;

    private void open(Callable<StarMapPinDialog> dialogs) {
        assumeFalse(GraphicsEnvironment.isHeadless());
        dialog = inTheWindow(dialogs);
    }

    private void openNew(Tone proposed) {
        open(() -> StarMapPinDialog.forNew(null, "Jita", new Pin(JITA, proposed, ""), saved::add));
    }

    private void openChange(String note) {
        open(() -> StarMapPinDialog.forChange(null, "Jita", new Pin(JITA, Tone.BLUE, note), saved::add,
                () -> removed++));
    }

    @AfterEach
    void tearDown() {
        if (dialog != null) {
            runInTheWindow(dialog::dispose);
        }
    }

    private JTextField note() {
        return Parts.all(dialog, JTextField.class).getFirst();
    }

    private List<JToggleButton> tones() {
        return Parts.all(dialog, JToggleButton.class);
    }

    private List<String> chosen() {
        return tones().stream().filter(AbstractButton::isSelected).map(JToggleButton::getToolTipText).toList();
    }

    private void choose(Tone tone) {
        runInTheWindow(() -> tones().get(tone.ordinal()).doClick());
    }

    private List<String> buttons() {
        return Parts.all(dialog, AbstractButton.class).stream().map(AbstractButton::getText)
                .filter(text -> text != null && !text.isEmpty()).toList();
    }

    @Test
    void aNewPinHasTheNoteAndTheColorYouGiveIt() {
        openNew(Tone.GREEN);
        assertEquals("New Pin", dialog.getTitle());
        assertTrue(Parts.texts(dialog).contains("Jita"), () -> Parts.texts(dialog).toString());
        assertEquals(List.of("Green"), chosen());
        assertFalse(buttons().contains("Remove Pin"));

        runInTheWindow(() -> note().setText(" Staging "));
        choose(Tone.VIOLET);
        assertEquals(List.of("Violet"), chosen());
        Parts.press(dialog, "Save");

        assertEquals(List.of(new Pin(JITA, Tone.VIOLET, "Staging")), saved);
        assertFalse(dialog.isDisplayable());
    }

    @Test
    void everyColorCanBeToldWithoutSeeingIt() {
        openNew(Tone.RED);

        List<String> names = Arrays.stream(Tone.values()).map(Tone::toString).toList();
        assertEquals(names, tones().stream().map(JToggleButton::getToolTipText).toList());
        assertEquals(names, tones().stream().map(tone -> tone.getAccessibleContext().getAccessibleName()).toList());
    }

    @Test
    void aPinKeepsWhatYouDoNotChange() {
        openChange("Market alt");
        assertEquals("Change Pin", dialog.getTitle());
        assertEquals("Market alt", note().getText());
        assertEquals(List.of("Blue"), chosen());

        Parts.press(dialog, "Save");

        assertEquals(List.of(new Pin(JITA, Tone.BLUE, "Market alt")), saved);
        assertEquals(0, removed);
    }

    @Test
    void aPinIsRemovedWithItsButton() {
        openChange("Market alt");

        Parts.press(dialog, "Remove Pin");

        assertEquals(1, removed);
        assertEquals(List.of(), saved);
        assertFalse(dialog.isDisplayable());
    }

    @Test
    void nothingChangesWithCancel() {
        openChange("Market alt");
        choose(Tone.PINK);

        Parts.press(dialog, "Cancel");

        assertEquals(List.of(), saved);
        assertEquals(0, removed);
        assertFalse(dialog.isDisplayable());
    }

    @Test
    void aNoteThatIsTooLongIsNotSaved() {
        openChange("");
        runInTheWindow(() -> {
            note().setText("x".repeat(StarMapPinDialog.LONGEST_NOTE + 1));
            assertEquals("error", note().getClientProperty("JComponent.outline"));
            try (MockedStatic<Inputs> inputs = mockStatic(Inputs.class, CALLS_REAL_METHODS)) {
                Parts.button(dialog, "Save").doClick();
                inputs.verify(() -> Inputs.reject(note(), "A note has at most 60 letters"));
            }
        });
        assertEquals(List.of(), saved);
        assertTrue(dialog.isDisplayable());

        String longest = "x".repeat(StarMapPinDialog.LONGEST_NOTE);
        runInTheWindow(() -> note().setText(longest + "  "));
        Parts.press(dialog, "Save");

        assertEquals(List.of(new Pin(JITA, Tone.BLUE, longest)), saved);
    }
}
