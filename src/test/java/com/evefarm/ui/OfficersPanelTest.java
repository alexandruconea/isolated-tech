package com.evefarm.ui;

import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.model.OfficerSighting;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.KillService;
import com.evefarm.service.OfficerService;
import com.evefarm.service.SavedFilterService;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.Keys;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JComboBox;
import javax.swing.JTable;
import javax.swing.JTextField;
import java.awt.event.KeyEvent;
import java.time.Instant;
import java.util.List;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(ScaledLook.class)
class OfficersPanelTest {

    private static final Instant SEEN = Instant.parse("2026-12-20T18:00:00Z");
    private static final String BELT = "9UY4-H III - Asteroid Belt 1";

    private final OfficerService officers = mock(OfficerService.class);

    private static OfficerSighting sighting() {
        return new OfficerSighting(1, 7, "Aurelia Vex", "Setele Schellan", "Officer", SEEN, null, 0, "9UY4-H", SEEN,
                null, 0, 0, null, null, null, List.of());
    }

    @Test
    void theNameOfABeltIsStillCompletedAfterTheScaleChanged() throws Exception {
        when(officers.listSightings()).thenReturn(List.of(sighting()));
        when(officers.listBelts("9UY4-H")).thenReturn(List.of(BELT));
        OfficersPanel panel = inTheWindow(() -> Scale.drawnElsewhere(new OfficersPanel(new TableServices(
                mock(TableColumnStateDao.class), mock(SavedFilterService.class), mock(ItemIconService.class)),
                officers, mock(KillService.class))));
        JTable sightings = Parts.all(panel, JTable.class).getFirst();
        JComboBox<?> belt = Parts.all(panel, JComboBox.class).getFirst();
        runInTheWindow(panel::onShown);
        Parts.until(() -> sightings.getRowCount() == 1, () -> Parts.texts(panel));
        runInTheWindow(() -> sightings.setRowSelectionInterval(0, 0));
        Parts.until(() -> belt.getItemCount() == 1, () -> Parts.texts(panel));

        ScaledLook.scale(150);
        JTextField editor = (JTextField) belt.getEditor().getEditorComponent();
        editor.setSize(400, 30);
        Keys.type(editor, "9uy");
        Keys.press(editor, KeyEvent.VK_TAB);
        assertEquals(BELT, editor.getText());
    }
}
