package com.evefarm.ui;

import com.evefarm.model.NpcCorporationRow;
import com.evefarm.service.ItemIconService;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JSpinner;
import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.Mockito.mock;

class LpTargetDialogTest {

    private static final NpcCorporationRow SISTERS = new NpcCorporationRow(1000130, "Sisters of EVE");
    private static final NpcCorporationRow NAVY = new NpcCorporationRow(1000035, "Caldari Navy");

    private final List<String> saved = new ArrayList<>();
    private LpTargetDialog dialog;

    private void open(Callable<LpTargetDialog> dialogs) {
        assumeFalse(GraphicsEnvironment.isHeadless());
        dialog = inTheWindow(dialogs);
    }

    @AfterEach
    void tearDown() {
        if (dialog != null) {
            runInTheWindow(dialog::dispose);
        }
    }

    private JSpinner target() {
        return Parts.all(dialog, JSpinner.class).getFirst();
    }

    @Test
    void theTargetOfACorporationIsChanged() {
        open(() -> LpTargetDialog.forCorporation(null, mock(ItemIconService.class), SISTERS, 1_500, "Used by 3 lines",
                target -> saved.add("Sisters " + target)));
        assertEquals(1_500.0, target().getValue());
        assertTrue(Parts.texts(dialog).containsAll(List.of("Sisters of EVE", "Used by 3 lines")),
                () -> Parts.texts(dialog).toString());

        runInTheWindow(() -> target().setValue(1_750.5));
        Parts.press(dialog, "Save");

        assertEquals(List.of("Sisters 1750.5"), saved);
        assertFalse(dialog.isDisplayable());
    }

    @Test
    void aTargetIsNeverBelowZeroAndNothingIsSavedWithCancel() {
        open(() -> LpTargetDialog.forTheOthers(null, -5, target -> saved.add("others " + target)));

        assertEquals(0.0, target().getValue());
        assertTrue(Parts.texts(dialog).contains("Every other corporation"));
        Parts.press(dialog, "Cancel");

        assertEquals(List.of(), saved);
    }

    @Test
    void aNewTargetIsForTheCorporationThatIsChosen() {
        open(() -> LpTargetDialog.forNewOne(null, List.of(NAVY, SISTERS), SISTERS.corporationId(), 1_000,
                (corporation, target) -> saved.add(corporation.corporationName() + " " + target)));
        JComboBox<?> corporations = Parts.all(dialog, JComboBox.class).getFirst();
        assertEquals("Sisters of EVE", corporations.getSelectedItem());

        runInTheWindow(() -> corporations.setSelectedItem("Caldari Navy"));
        Parts.press(dialog, "Save");

        assertEquals(List.of("Caldari Navy 1000.0"), saved);
    }
}
